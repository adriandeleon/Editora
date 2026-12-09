---
title: "Shell & Bash"
description: "O servidor de linguagem Bash, o ShellCheck e o shfmt, a execução de scripts de shell e a depuração de Bash."
source: b5d240838eca
---

Os scripts de shell recebem inteligência de código do `bash-language-server` com o ShellCheck e o shfmt, são executados a partir do gutter, e os scripts Bash são depurados com o bashdb. O que todas as linguagens compartilham está nas páginas de [servidores de linguagem](/docs/lsp), de [execução](/docs/run-debug) e de [depuração](/docs/debugging).

## Servidor de linguagem

Os scripts de shell usam o **bash-language-server** (`bash-language-server start`).
Ele atende arquivos `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command` e `.bats`,
dotfiles de shell como `.bashrc` e `.profile`, arquivos cujo shebang
indica um shell, e qualquer arquivo com uma linha `# shellcheck shell=bash` (ou `sh`, `dash`,
`ksh`) perto do início, como um arquivo `.inc` incluído com source. Um `PKGBUILD` também é
um script de shell; as variáveis `pkgname`, `pkgver` e as outras do makepkg não são
reportadas como não usadas (SC2034) nem como não definidas (SC2154).

Se os servidores de linguagem estiverem desativados (Configurações → LSP), o primeiro script de shell que uma janela
abre pergunta **Ativar a inteligência de código para scripts de shell?** com **Ativar** e
**Agora não**, uma vez por janela, como a [oferta do Python](/docs/python#language-server).

Os arquivos de inicialização do zsh (`.zshrc`, `.zshenv`, `.zprofile`, `.zlogin`, `.zlogout`)
não são abertos no servidor Bash. O ShellCheck não tem modo zsh e reportaria
erros em zsh válido, então esses arquivos recebem realce e dobramento, mas nenhum
servidor de linguagem. Um script zsh (um arquivo `.zsh`, um shebang zsh ou uma
linha `# shellcheck shell=zsh`) continua no servidor para autocompletar, hover e
símbolos, mas nada o analisa: o erro "only supports sh/bash" do ShellCheck fica
oculto, e o contador de problemas diz **Não verificado: o ShellCheck não tem modo
zsh**.

Os scripts fora de qualquer repositório Git (em `~/bin`, `/etc` ou uma pasta avulsa)
compartilham um servidor Bash por janela, que não lê nenhum outro script em
segundo plano.

### Instalar o servidor Bash

**Instalar** no banner, em Configurações → LSP ou no Doctor instala o
bash-language-server **5.8.1** com npm, a versão com que o Editora é testado,
junto com o ShellCheck e o shfmt quando estão faltando. Ele precisa do **Node.js
20 ou mais recente**; com um Node.js mais antigo, a instalação para e diz qual versão
encontrou. A linha **Bash / Shell** do Doctor mostra a versão instalada e avisa,
com **Atualizar**, quando ela é anterior à 5.7. Um comando Bash que você definiu nas Configurações
e que não é encontrado recebe um banner que abre as Configurações em vez de instalar.

O bash-language-server é um programa Node.js. Quando o Editora inicia onde o `node`
não está no `PATH` (a partir de um lançador da área de trabalho, sem a configuração do nvm), o servidor
não consegue iniciar: o Doctor diz que o servidor precisa do Node.js, e o botão **Reiniciar servidores
de linguagem** dele tenta de novo depois que isso for corrigido.

### ShellCheck e shfmt

O servidor Bash encontra problemas com o **ShellCheck** e formata com o **shfmt**.
Sem o ShellCheck, um script não recebe diagnósticos; sem o shfmt, **Formatar
documento** não altera nada. O Editora mostra se cada um está presente:

- O cartão **Bash / Shell** em **Configurações → LSP** tem um campo de comando e uma
  linha Detectado para cada um, por exemplo *ShellCheck: encontrado (/usr/bin/shellcheck)*
  ou *shfmt: não encontrado*.
- O [Doctor](/docs/doctor) tem uma linha **ShellCheck** e uma **shfmt**
  sob o servidor Bash / Shell.
- Abrir um script quando o servidor está instalado mas o ShellCheck ou o shfmt não está
  mostra um banner que diz o que se perde (*O ShellCheck e o shfmt não estão
  instalados — os scripts de shell não mostram problemas nem são formatados*) com **Instalar**
  e **Agora não**. Agora não vale para a janela. Formatar documento sem o shfmt
  diz que o shfmt não foi encontrado.

Para instalá-los, use o botão **Instalar…** ao lado de qualquer uma das linhas nas Configurações,
o botão Instalar… no Doctor, ou **Instalar: ShellCheck e shfmt**
(`install.shellTools`) na paleta, que instala o que estiver faltando.
O Editora baixa a versão oficial para o seu sistema (ShellCheck 0.11.0 e
shfmt 3.14.1, para Linux x64 e arm64, macOS Intel e Apple silicon, e
Windows x64). Ele verifica cada download contra um hash SHA-256 embutido no
Editora e recusa um que não corresponda, então nada é instalado a partir de um
arquivo alterado ou danificado. Os programas vão para `plugins/tools` na sua pasta de
configuração.

Os campos **Comando do ShellCheck** e **Comando do shfmt** no cartão Bash escolhem
qual cópia o servidor executa. Vazios, usam a cópia que o Editora instalou,
senão o programa com esse nome no seu `PATH`. Um caminho que você informa sempre prevalece.
Em um [host remoto](/docs/lsp#language-servers-on-a-remote-host), em um contêiner e no
WSL, o ShellCheck e o shfmt são os que o `PATH` daquele lado encontra.

![shelf.sh com achados do ShellCheck sublinhados e a janela Problemas listando três deles com os seus códigos: item appears unused (SC2034), missing_variable is referenced but not assigned (SC2154) e Double quote to prevent globbing and word splitting (SC2086)](/screenshots/docs/shell-shellcheck.png "Achados do ShellCheck vindos do servidor Bash, sublinhados no script e listados em Problemas.")

### Opções do servidor Bash

O cartão Bash / Shell também reúne as configurações do próprio servidor:

| Configuração | O que faz |
| --- | --- |
| Analisar com o ShellCheck | Ativado por padrão. Desativado: os scripts não recebem problemas do ShellCheck e o Editora para de dizer que o ShellCheck está faltando; autocompletar, hover e navegação continuam funcionando |
| Formatar com o shfmt | Ativado por padrão. Desativado: Formatar documento deixa os scripts como estão e o Editora para de dizer que o shfmt está faltando |
| Argumentos do ShellCheck | Acrescentados a cada execução do ShellCheck, por exemplo `--severity=warning` para ocultar notas e dicas de estilo ou `--exclude=SC2034`. Coloque entre aspas um argumento que contenha espaços. Os arquivos incluídos com source já são seguidos, então `-x` não é necessário |
| Explicar as linhas source que o servidor não consegue seguir | Ativado por padrão. Uma linha `source` cujo caminho é calculado, como `source "$(dirname "$0")/lib.sh"` ou `source "${BASH_SOURCE%/*}/lib.sh"`, recebe uma dica. Acrescente `# shellcheck source=lib.sh` acima dela, e Ir para a definição, hover e autocompletar chegam a esse arquivo |
| Dialeto do shfmt | A sintaxe de shell que Formatar documento lê: Automático (pelo shebang), Bash, POSIX sh, mksh ou Bats |
| Recuar os ramos de case, Colocar && e \|\| no início da linha, Chave de abertura de uma função na própria linha, Espaço após redirecionamentos, Simplificar o código ao formatar, Manter o alinhamento em colunas | As chaves de estilo do shfmt, todas desativadas por padrão |
| Ignorar as opções do shfmt no .editorconfig | Se um `.editorconfig` define **qualquer** propriedade do shfmt (como `switch_case_indent`), todas as opções acima, incluindo o dialeto, são ignoradas para esse arquivo, a menos que esta esteja ativada |
| Scripts lidos em segundo plano | Quantos scripts do espaço de trabalho o servidor lê para Ir para símbolo e para o autocompletar entre arquivos (500 por padrão; 0 desativa) |
| Símbolos de todos os scripts do espaço de trabalho | Completa, encontra e renomeia funções e variáveis de todos os scripts, não só dos incluídos com source |
| Servidor explainshell | O endereço de um servidor [explainshell](https://github.com/idank/explainshell), para a ajuda do hover sobre as opções de um comando. O hover envia a ele a **linha de comando inteira** sob o cursor, incluindo qualquer senha ou token que ela contenha. Use `https://`; o `http://` simples só é aceito para esta máquina (`localhost`). Um hover que espera mais de 5 segundos desiste com *O explainshell não respondeu*. Vazio (o padrão) desativa |

Um projeto pode definir as mesmas opções para todos que o abrem, com um objeto `bashIde`
no seu `.editora/settings.json` (veja
[Substituições por projeto](/docs/lsp#per-project-overrides)). Ele usa os nomes de chave
do próprio servidor, os mesmos que a extensão Bash IDE do VS Code usa:

```json
{
  "bashIde": {
    "shellcheckArguments": ["--severity=warning"],
    "backgroundAnalysisMaxFiles": 2000,
    "globPattern": "**/*@(.sh|.bash|.inc)",
    "shfmt": { "caseIndent": true, "languageDialect": "bash" }
  }
}
```

As chaves são `shellcheckPath`, `shellcheckArguments` (uma string ou uma lista),
`explainshellEndpoint`, `backgroundAnalysisMaxFiles`,
`includeAllWorkspaceSymbols`, `enableSourceErrorDiagnostics`, `globPattern`,
`logLevel`, `shellcheckExternalSources`, `backgroundAnalysisIgnore`, e um
objeto `shfmt` com `path`, `languageDialect`, `simplifyCode`,
`binaryNextLine`, `caseIndent`, `funcNextLine`, `spaceRedirects`,
`keepPadding`, `ignoreEditorconfig` e `additionalArguments`.
`shellcheckExternalSources` e `backgroundAnalysisIgnore` precisam do
bash-language-server 5.7 ou mais recente. Uma chave que o projeto omite mantém a sua própria
configuração, e um valor do tipo errado é ignorado. `"shellcheckPath": ""` ou
`"shfmt": {"path": ""}` desativa essa ferramenta para o projeto.

O `bashIde` de um projeto só vale para os scripts desse projeto. Um script
de outra pasta aberto na mesma janela mantém as suas próprias configurações. O
caminho do ShellCheck, o caminho do shfmt, o servidor explainshell e qualquer chave que o Editora
não conhece indicam um programa a executar ou um lugar para onde enviar o seu código, então eles
só valem em uma pasta confiável, como os comandos de servidor de um projeto; as outras
chaves valem sempre. Quando um projeto substitui opções, o cartão Bash / Shell
diz quais.

### Formatar, renomear e encontrar referências em scripts

- **Formatar documento** diz por que o shfmt não conseguiu formatar um script, com a linha:
  *Não foi possível formatar: linha 5: `for` statement must end with `done`*. Um
  script `#!/bin/sh` que usa arrays ou `[[ ]]` é lido como POSIX sh, e a
  mensagem sugere mudar o shebang para bash ou definir o dialeto do shfmt.
  O servidor não consegue formatar uma seleção, então Formatar seleção formata o arquivo
  inteiro e avisa isso.
- **Renomear** funciona nas suas funções e variáveis, entre os arquivos que
  incluem uns aos outros com source. Em um comando como `echo`, `cd` ou `ls`, é recusado:
  *echo é um comando, não uma função nem uma variável definida nos seus scripts*. O
  novo nome precisa ser um nome de shell válido; um nome de função também pode conter `-`,
  `.` e `:`.
- **Localizar referências** em uma chamada lista todas as chamadas, incluindo aquela em que você está,
  e deixa de fora a definição.
- As **correções rápidas** dizem o que fazem: *Fix SC2006: Use $(...) notation instead of
  legacy backticks*. *Disable SC2086 for this command* acrescenta uma linha
  `# shellcheck disable=SC2086` acima do comando (o bash-language-server 5.8
  também a oferece para o arquivo inteiro); essas supressões aparecem em
  **Silenciar**, depois das correções.
- O **autocompletar** lista primeiro palavras-chave e trechos, depois as funções e variáveis
  do seu script, depois builtins e comandos, cada um com o seu rótulo. Depois de `$`
  ou `${`, oferece só variáveis.
- Uma biblioteca que você inclui com `source` e que muda no disco (um `git pull`, outro editor) é
  lida de novo, então Ir para a definição e o autocompletar a acompanham sem reiniciar.

As posições em uma linha com emoji ou outros caracteres fora do Plano Multilíngue
Básico estão corretas: o Editora converte as colunas do ShellCheck.

O bash-language-server não consegue seguir um `source` para dentro de uma pasta cujo caminho contém
um espaço ou outro caractere que precisa de escape em uma URL (`My Scripts`,
`Proyectos 2026`). Ir para a definição, hover e autocompletar entre arquivos não
funcionam para os scripts dali; os diagnósticos e tudo dentro de um único arquivo funcionam.

### Onde o ShellCheck encontra o .shellcheckrc

O ShellCheck procura um arquivo `.shellcheckrc` na raiz do espaço de trabalho do servidor (a
pasta do projeto ou do repositório) e nas pastas acima dela. Os scripts fora de qualquer
repositório compartilham um servidor cuja raiz fica na pasta de configuração do Editora, então um
`.shellcheckrc` ao lado de um script assim não é lido; use diretivas `# shellcheck`
no script, ou um `~/.shellcheckrc`. Um `.shellcheckrc` em uma subpasta do projeto não é
lido, porque o servidor entrega ao ShellCheck o texto do script e não o
caminho dele. Ponha as configurações compartilhadas no
`.shellcheckrc` da raiz, e use `# shellcheck disable=SC2086` (ou outras
diretivas `# shellcheck`) no próprio script para o que valer para
uma pasta ou um arquivo.

## Execução

<a id="running-scripts"></a>Um script de shell roda com o interpretador que o **shebang** dele indica, como `./script`
rodaria em um terminal, com as opções do shebang:

| Primeira linha | Executa |
| --- | --- |
| `#!/bin/bash -eu` | `/bin/bash -eu script` |
| `#!/usr/bin/env -S bash -e` | `bash -e script` |
| `#!/bin/sh` | `/bin/sh script` |
| `#!/usr/bin/env zsh` | `zsh script` |
| `#!/usr/bin/env python3` | `python3 script` |
| nenhuma | `bash script`, ou `zsh` para um arquivo `.zsh` |

As formas com `env` são lidas como o `env` as lê: `env -u NAME` executa o script
sem `NAME` definido, e `env -C DIR` o executa nessa pasta (Executar avisa sobre uma
pasta que não existe). `#!/bin/busybox sh` executa o shell do busybox. Quando o
caminho de um interpretador no shebang não existe nesta máquina, Executar usa o
comando com esse nome no seu `PATH`. Uma
[configuração de execução](/docs/run-debug#run-configurations) pode definir o seu próprio interpretador.

Uma execução de shell recebe `TERM=xterm-256color`, então os scripts que pedem cores ao `tput`
as recebem. Quando um script bash faz uma pergunta com `read -p "Name: "`, o
prompt aparece no console, embora o bash só imprima esses prompts para um
terminal; digite a resposta no campo de entrada.

Se o script tem finais de linha do Windows (CRLF) ou começa com uma marca de ordem de bytes,
Executar avisa antes, porque o bash então falha com erros que nunca mencionam a
causa. **Converter e executar** salva o arquivo com finais de linha LF (e UTF-8
sem marca de ordem de bytes) e o executa; **Executar mesmo assim** o executa como está. Quando
o `.editorconfig` exige CRLF para o arquivo, só Executar mesmo assim é oferecido.

No **Windows**, `bash` e `sh` vêm do **Git Bash**: o que fica ao lado do
`git.exe` no seu `PATH`, depois uma instalação padrão do Git for Windows, depois qualquer outro
`bash` no seu `PATH` (MSYS2, Cygwin). O lançador do WSL em `System32` nunca é
usado, porque não consegue abrir um caminho do Windows. As linhas digitadas no console
chegam ao script com finais de linha Unix.

Um script Bash também pode ser depurado: veja [Depurar Bash](#debugging). Um
script de outro shell, como zsh ou fish, não pode; use
[Executar com rastreio](/docs/run-debug#run-with-trace) para ver cada linha enquanto ela roda.

## Depuração

Um script Bash é depurado com o bashdb, por meio do Bash Debug (vscode-bash-debug),
o adaptador da extensão Bash Debug do VS Code. **Depurar: Iniciar / Continuar**
(`debug.start`: `C-c C-d d` no mapa de teclas Emacs, F5 nos mapas de teclas VS Code, CUA e
Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA) ou **Depurar arquivo** executa o script com o bashdb que
o Bash Debug traz, na pasta do script, com os argumentos definidos por **Arquivo: Executar
com argumentos…**, e roda até o seu primeiro ponto de interrupção. Passar por cima, Entrar e
Sair vão de linha em linha, e a saída do script chega ao console de depuração.

Um script é depurado quando o shebang dele indica `bash` ou `sh`, ou quando ele não tem
shebang. Um script de outro shell, como um arquivo `.zsh` ou `.fish` ou um
script `#!/usr/bin/env zsh`, não pode ser: Depurar avisa isso e aponta para
[Executar com rastreio](/docs/run-debug#run-with-trace). Uma
[configuração de execução](/docs/run-debug#run-configurations) de shell também não pode ser depurada; abra o
script dela e depure-o.

Variáveis lista só o que o bashdb fornece, como `$PWD` e `$?`. Leia uma
variável em uma [inspeção](/docs/debugging-values#watches), no console de depuração ou passando o mouse sobre ela: `total`,
`$total` e `${total}` dão todos o valor dela. O Bash não tem exceções, então não
há pontos de interrupção de exceção. Uma configuração `bashdb` do
[launch.json](/docs/debugging-sessions#launchjson-configurations)
inicia um script como o VS Code faz; o Bash Debug não consegue
se anexar a um script que já está rodando.

O Bash Debug roda no Node.js e usa o `bash`, o `cat`, o `mkfifo` e o `pkill`
do seu `PATH`. O Editora encontra o Bash Debug
como definido no cartão **Bash (bashdb)** de **Configurações → Depuração** (o
`bashDebug.js` dele), senão na própria instalação, senão na extensão Bash Debug
do VS Code (`rogalmic.bash-debug`). O **Instalar…** do cartão baixa o Bash Debug
0.3.9 do Open VSX, com o seu próprio bashdb; o próprio Bash não é instalado pelo
Editora.

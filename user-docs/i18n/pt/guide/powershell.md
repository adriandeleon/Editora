---
title: "PowerShell"
description: "Inteligência de código e depuração de PowerShell com o PowerShell Editor Services."
source: b8df88f76b2a
---

O PowerShell recebe inteligência de código e depuração do PowerShell Editor Services
(PSES), o motor da extensão PowerShell do VS Code, que roda no `pwsh`
(PowerShell 7). O Editora não instala nenhum dos dois; veja
[Instalar o PSES](#installing-pses).

![shelf.ps1 no editor, com o bloco param e a lista de itens, e o painel Estrutura listando as funções Invoke-Checkout, ConvertTo-Quantity e Invoke-Restock](/screenshots/docs/lang-powershell.png "Um script PowerShell e o esboço dele no painel Estrutura.")

## Servidor de linguagem

<a id="code-intelligence"></a>O PSES é o [servidor de linguagem](/docs/lsp) do PowerShell: diagnósticos do
PSScriptAnalyzer (um alias em um script, uma variável não usada), autocompletar,
hover, ir para a definição, referências, renomear, formatação, símbolos do documento e
dobramento. Um **Comando do servidor PowerShell** em branco em **Configurações → LSP** inicia
o PSES de onde o depurador o encontra, no `pwsh`; defina um comando seu para
iniciá-lo de outra forma.

## Execução

Um script `.ps1` tem um ▶ na primeira linha. **Executar arquivo** (`file.run`: `C-c r`
no mapa de teclas Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no VS Code) o executa com
`pwsh -NoLogo -NoProfile -File`, na pasta dele, com os argumentos definidos por
**Arquivo: Executar com argumentos…**. No Windows sem `pwsh`, o
`powershell` do Windows PowerShell o executa. Um módulo (`.psm1`) ou arquivo de dados (`.psd1`) não tem ▶.

## Depuração

**Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` no mapa de teclas Emacs,
F5 nos mapas de teclas VS Code, CUA e Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA) em um `.ps1` o depura no PSES,
na pasta dele, com os argumentos dele:

- **Pontos de interrupção**, com condições, contagens de acertos e mensagens de log, e
  **pontos de interrupção de função** pelo nome de um comando.
- **Passo a passo**, a **pilha de chamadas** e **Variáveis** nos escopos do PowerShell:
  Auto, Local, Script e Global. **Definir valor** altera uma variável.
- O **console de depuração** avalia uma expressão no frame parado.
- **A saída do script** chega ao console de depuração enquanto ele roda: a saída dele,
  `Write-Host`, avisos (`WARNING:`), mensagens verbose e de debug, e erros,
  formatados como o próprio console do PowerShell os formata.

Uma configuração do **launch.json** do tipo `PowerShell` com `request: launch`
executa o seu `script`, um arquivo ou um comando, com os seus `args` e `cwd`, da mesma
forma. Anexar a um PowerShell em execução não é suportado.

O PSES não tem console próprio em uma sessão de depuração (o console dele precisa de um
terminal de verdade), então o script roda embrulhado: os fluxos dele são mesclados e escritos na
saída de erro padrão do PSES, que o console de depuração mostra. Um script que lê
entrada com `Read-Host` não recebe nenhuma.

## Instalar o PSES

Instale o [PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell),
e a extensão PowerShell do VS Code ou o zip de release do PSES em
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases).
O Editora encontra o `Start-EditorServices.ps1` do PSES:

- no caminho definido em **Configurações → Depuração → PowerShell**: o script, ou
  a pasta em que você descompactou o release;
- senão, na própria pasta do Editora, `plugins/dap/powershell` dentro da pasta de
  configurações dele (`~/.editora`): descompacte o release ali e nada precisa ser configurado;
- senão, na extensão PowerShell do VS Code (`ms-vscode.powershell`), a mais recente.

O cartão **PowerShell** de **Configurações → Depuração** diz se ele foi encontrado,
e o **Doctor** tem uma linha para ele.

---
title: "Lua"
description: "Inteligência de código de Lua com o lua-language-server, e depuração com o Local Lua Debugger."
source: 887508a09ea9
---

O Lua recebe inteligência de código do **lua-language-server** e depuração do
**Local Lua Debugger**, o depurador da extensão Local Lua Debugger do VS Code.

![shelf.lua no editor e o painel Estrutura listando as funções locais item, checkout e parse_quantity, com a linha em que cada uma começa](/screenshots/docs/lang-lua.png "Um script Lua e o esboço dele no painel Estrutura.")

## Servidor de linguagem

<a id="code-intelligence"></a>O `lua-language-server` é o [servidor de linguagem](/docs/lsp) do Lua: diagnósticos,
autocompletar, hover, ir para a definição, referências, renomear e símbolos do documento.
O Editora o encontra no seu `PATH`, ou no comando definido no cartão Lua de
**Configurações → LSP**; o **Instalar…** do cartão baixa o release dele
para o seu sistema na sua pasta de configuração
(veja [Instalação com um clique](/docs/lsp#one-click-install)).

## Execução

Um arquivo Lua não tem ▶ nem Executar arquivo. Execute um script sob o depurador com
**Depurar: Iniciar / Continuar** (veja [Depuração](#debugging)), ou com `lua` no
[Terminal](/docs/terminal).

## Depuração

**Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` no mapa de teclas Emacs,
F5 nos mapas de teclas VS Code, CUA e Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA) em um script `.lua`
o depura, na pasta dele, com os argumentos definidos por **Arquivo: Executar com argumentos…**:

- **Pontos de interrupção**, com condições.
- **Passo a passo** e a **pilha de chamadas**.
- **Variáveis**: as variáveis locais do frame, os upvalues e as globais. **Definir valor**
  altera uma variável.
- **Inspeções**, hovers e o console de depuração avaliam uma expressão no
  frame parado.
- Um erro lançado **para** o programa onde foi lançado.
- **A saída do script** aparece no console de depuração.

O script roda no `lua` do seu `PATH`; sem ele, o Editora usa o
primeiro que encontrar entre `lua5.4`, `lua5.3`, `luajit`, `lua5.2` e `lua5.1`.

Uma configuração do **launch.json** do tipo `lua-local` com `request: launch`
também funciona, como no VS Code: o seu `program` indica o interpretador `lua` e
o `file` a executar, com os seus `args` e `cwd`. O Local Lua Debugger só inicia
scripts, então um attach `lua-local` não é suportado.

## Instalar o Local Lua Debugger

O Editora encontra o `debugAdapter.js` do Local Lua Debugger:

- no caminho definido no cartão **Lua (local-lua-debugger)** de
  **Configurações → Depuração** (o arquivo ou a pasta dele);
- senão, na própria instalação do Editora, que o **Instalar…** do cartão baixa
  (Local Lua Debugger 0.3.3, verificado contra o SHA-256 dele);
- senão, na extensão Local Lua Debugger do VS Code
  (`tomblind.local-lua-debugger-vscode`).

O depurador roda no **Node.js**, que precisa estar no seu `PATH`. A chave
**Ativar a depuração Lua** do cartão desativa e ativa a depuração de Lua, e o
[Doctor](/docs/doctor) tem uma linha para ela.

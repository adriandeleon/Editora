---
title: "Rust"
description: "O rust-analyzer, a execução de programas e testes Rust com o Cargo, e a depuração de Rust com o CodeLLDB: valores Rust e panics."
source: d4193b5a4da5
---

O Rust recebe inteligência de código do `rust-analyzer`, executa e testa com o Cargo,
e depura com o CodeLLDB.

## Servidor de linguagem

O servidor de linguagem do Rust é o `rust-analyzer`. O Editora o encontra no PATH ou
o instala para você; veja [servidores de linguagem](/docs/lsp#servers-are-auto-detected-never-bundled).

Em um projeto, o servidor de um arquivo Rust inicia no workspace Cargo dele: a
pasta mais externa acima do arquivo, dentro do projeto, cujo `Cargo.toml` tem uma
tabela `[workspace]`. Sem nenhuma, ele inicia no próprio crate do arquivo, o
`Cargo.toml` mais próximo acima dele. Assim, um crate aninhado no fundo de um projeto, como
`services/api`, também recebe inteligência de código, e todos os arquivos de um crate ou
workspace compartilham um servidor.

## Execução

**Executar arquivo** (`file.run`: `C-c r` no mapa de teclas Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no VS Code) executa um arquivo Rust que
tem um `fn main`, a partir do seu pacote Cargo, o `Cargo.toml` mais próximo acima dele. Um
arquivo fora de um pacote não é executado; a linha de status avisa isso. O Editora salva os
arquivos Rust editados do pacote, executa `cargo build` (`cargo build --example name`
para um arquivo em `examples/`) na pasta do pacote, e então executa o programa compilado
a partir desse arquivo: um programa de `src/bin/` ou um exemplo pelo próprio arquivo, senão
o programa principal do pacote. O build e a saída do programa aparecem em tempo real na
janela **Executar**.

Um build executa os scripts `build.rs` e as macros procedurais do pacote e
das dependências dele, então o primeiro em uma pasta pede que você
[confie na pasta](/docs/trusted-folders); recusar não compila nada.
**Arquivo: Executar com argumentos…** (`file.runWithArgs`) pede os argumentos do
programa; eles são guardados para esse arquivo e usados por todos os Executar arquivo seguintes.

## Testes

**Executar teste no cursor** (`test.runAtCaret`) em uma função `#[test]` (ou
`#[tokio::test]` e semelhantes) compila o binário de testes (`cargo test --no-run`,
com `--test name` para um teste de integração em `tests/`) e executa só esse teste,
pelo caminho dele, exatamente. A saída vai para a janela Executar.

**Executar testes** (`test.run`) em um projeto Cargo executa `cargo test` e preenche a
janela [Resultados dos testes](/docs/test-runner), onde os testes que falharam podem ser
executados de novo. Depurar um teste é descrito em [Depuração](#debugging).

## Depuração

O Rust é depurado com o [CodeLLDB](https://github.com/vadimcn/codelldb), o LLDB
com os formatadores do Rust, como o VS Code o depura com o rust-analyzer. Um arquivo Rust é
depurado a partir do seu pacote Cargo, o `Cargo.toml` mais próximo acima dele; fora de um
pacote, Depurar avisa isso. **Depurar: Iniciar / Continuar** (`debug.start`:
`C-c C-d d` no mapa de teclas Emacs, F5 nos mapas de teclas VS Code, CUA e Sublime Text,
Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA), ou **Depurar arquivo** no menu de clique direito do editor, depura, conforme
onde o cursor está:

- em uma função `#[test]` (ou `#[tokio::test]` e semelhantes): só esse teste,
  no binário de testes dele. **Depurar teste no cursor** (`test.debugAtCaret`) faz o
  mesmo.
- em um arquivo de teste de integração (`tests/*.rs`), fora de um teste: todos os testes dele.
- em um arquivo de `examples/`: esse exemplo.
- em qualquer outro lugar: o programa do pacote. Em uma biblioteca sem programa, os
  testes do arquivo.

O Cargo compila primeiro, no console de depuração, depois que o Editora salva os arquivos
Rust editados do pacote. Um build executa os scripts `build.rs` e as macros procedurais do
pacote e das dependências dele, então o primeiro em uma pasta pede que você
[confie na pasta](/docs/trusted-folders), como uma tarefa Cargo faz;
recusar não compila nada. Parar encerra o build, e um build que falha não inicia
nada. O CodeLLDB então depura o programa ou o binário de testes que o Cargo compilou, com os
argumentos definidos por **Arquivo: Executar com argumentos…**. **Reiniciar** compila e executa
o mesmo programa ou teste de novo.

- Os **valores** aparecem como valores Rust: uma `String` ou um `&str` é lido como o seu texto, e
  um `Vec` ou um `HashMap` se expande nos seus itens.
- **Um panic** para o programa onde aconteceu: o
  [ponto de interrupção de exceção](/docs/debugging-breakpoints#exception-breakpoints) **Rust: on panic** vem ativado por padrão.
- Os **pontos de interrupção** aceitam condições, contagens de acertos e mensagens de log, e
  **passo a passo**, **Inspeções** e a [visualização Threads](/docs/debugging-threads#threads-view) funcionam.
- Com a [entrada do programa](/docs/debugging#program-input-in-the-debug-console) ativada, o Editora inicia
  o programa para o CodeLLDB, então o programa lê as linhas digitadas no console
  de depuração.
- As [visualizações Desmontagem e Memória](/docs/debugging-threads#disassembly-and-memory) mostram o
  código de máquina e a memória do programa, e avançam instrução por instrução.

![shelf.rs pausado na linha 49, total += subtotal, com valores inline como item: {sku:"A-2", name:"Notebook", quantity:3, …} nas linhas acima, e a janela Depurar embaixo: a pilha de chamadas em shelf::shelf::checkout, e Variáveis com lines, um Vec\<String\> de tamanho 2, expandido em "A-1  Pencil …" e "A-2  Notebook …", depois total, item e discount = None](/screenshots/docs/debug-rust-values.png "Um programa Rust em um ponto de interrupção: um Vec se expande nos seus itens, e cada String é lida como o seu texto.")

[Anexar a um processo](/docs/debugging-sessions#attach-to-process) anexa o CodeLLDB a um programa Rust
que já está rodando, no Linux, quando ele foi compilado com informações de depuração.
Parar deixa esse programa rodando.
[Anexar a um programa remoto](/docs/debugging-sessions#attach-to-a-remote-program) depura um
programa Rust sob o `gdbserver` em outra máquina ou em um contêiner.
[Abrir core dump](/docs/debugging-sessions#opening-a-core-dump)
abre no CodeLLDB o core que um programa Rust que travou deixou.

## Instalar o CodeLLDB

O CodeLLDB não vem embutido. O Editora o encontra como definido no cartão **Rust, C e C++
(CodeLLDB)** de **Configurações → Depuração** (o programa `codelldb`, ou a
pasta de uma extensão CodeLLDB descompactada), senão na própria instalação, senão na
extensão CodeLLDB do VS Code (`vadimcn.vscode-lldb`), senão no PATH. O
**Instalar…** do cartão baixa o CodeLLDB 1.12.3, a versão testada com o Editora,
para Linux, macOS ou Windows, verifica o checksum SHA-256 dele e o descompacta na
sua pasta de configuração. O Cargo e o Rust vêm do rustup; o Editora não os
instala. A chave do cartão, **Ativar a depuração Rust (CodeLLDB)**, vem ativada por
padrão, e o [Doctor](/docs/doctor) verifica o CodeLLDB.

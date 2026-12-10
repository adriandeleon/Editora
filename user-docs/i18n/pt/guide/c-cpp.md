---
title: "C & C++"
description: "O clangd, a execução de programas C e C++ e de testes GoogleTest, Catch2 e doctest, e a depuração com CodeLLDB ou GDB."
source: 0a7768471bfd
---

O C e o C++ recebem inteligência de código do `clangd`, executam os seus programas e testes
a partir do CMake, do Make ou de um arquivo avulso, e depuram com CodeLLDB ou GDB.

## Servidor de linguagem

O servidor de linguagem de C e C++ é o `clangd`. O Editora o encontra no PATH ou
o instala para você; veja [servidores de linguagem](/docs/lsp#servers-are-auto-detected-never-bundled).

## Execução

**Executar arquivo** (`file.run`: `C-c r` no mapa de teclas Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no VS Code) em um arquivo C ou C++ com
um `main` compila o programa como [Depurar arquivo](#debugging) o compila (CMake, Make,
ou o arquivo sozinho), com a mesma pergunta de confiança, e depois o executa na janela
**Executar** com os argumentos definidos por **Arquivo: Executar com argumentos…**
(`file.runWithArgs`). Um arquivo de testes executa os seus testes (veja [Testes](#tests)).

## Testes

Um arquivo C ou C++ que inclui GoogleTest (`gtest/gtest.h`, `gmock/gmock.h`),
Catch2 (`catch2/catch_…`, ou o `catch.hpp` do Catch2 2) ou doctest
(`doctest/doctest.h`, `doctest.h`) é um arquivo de testes. Cada teste tem um ▶ no
gutter, e a primeira linha tem um para o arquivo inteiro:

- **GoogleTest:** `TEST`, `TEST_F`, `TEST_P` (cada valor com que é
  instanciado), `TYPED_TEST` e `TYPED_TEST_P`.
- **Catch2:** `TEST_CASE`, `TEST_CASE_METHOD`, `SCENARIO`, `SCENARIO_METHOD`
  e os casos de teste com template (cada tipo).
- **doctest:** `TEST_CASE`, `TEST_CASE_FIXTURE`, `SCENARIO` e
  `TEST_CASE_TEMPLATE`.

Um teste criado por uma macro do próprio projeto não é reconhecido.

O programa dele é compilado como [Depurar arquivo](#debugging) o compila (CMake, Make, ou
o arquivo sozinho), e depois executado com o filtro do próprio teste: `--gtest_filter` para o
GoogleTest, o nome do teste como especificação de teste do Catch2, `--test-case` para o doctest.

- **Executar arquivo** e o ▶ da primeira linha executam todos os testes do programa.
- **Executar teste no cursor** (`test.runAtCaret`) e o ▶ de um teste executam esse teste; com
  o cursor fora de todos os testes, todos os testes rodam.
- **Depurar teste no cursor** (`test.debugAtCaret`), e **Depurar este teste** no menu de um
  ▶, depuram o programa no CodeLLDB ou no GDB, executado com o filtro do teste.

Os resultados preenchem [Resultados dos testes](/docs/test-runner): cada teste
aprovado, reprovado ou ignorado, uma verificação que falhou com os seus valores e a sua seção, e
uma linha que abre a linha onde ela falhou. **Reexecutar testes**, **Reexecutar testes com falha** e
**Reexecutar este teste** compilam o programa de novo antes. Os frameworks de teste não são
instalados pelo Editora; o `find_package` do CMake (ou o seu Makefile) os encontra.
O CTest não é executado: o programa de testes roda diretamente.

## Depuração

O C e o C++ são depurados com o mesmo [CodeLLDB](/docs/rust#debugging) que o Rust, ou
com o GDB se você o escolher. **Depurar: Iniciar / Continuar** (`debug.start`:
`C-c C-d d` no mapa de teclas Emacs, F5 nos mapas de teclas VS Code, CUA e Sublime Text,
Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA) ou **Depurar arquivo** no menu de clique direito do editor compila o programa
antes, no console de depuração, depois que o Editora salva os arquivos C e C++ editados
do projeto:

- **Em um projeto CMake** (um `CMakeLists.txt` na pasta do arquivo ou acima),
  configura um build Debug em `build/editora-debug` e o compila, e depois
  depura o programa cujas fontes contêm o arquivo, senão o único
  programa do projeto.
- **Em um projeto Make** (o makefile mais próximo acima do arquivo), executa `make`
  nessa pasta e depois depura o programa que ele compilou: o que tem o nome do
  arquivo, na pasta ou no `bin/` ou `build/` dela, senão o único, senão o
  mais recente.
- **Um arquivo fora de um projeto** é compilado com `cc`, ou `c++` para C++, com
  `-g -O0`, na pasta de cache do Editora. Um cabeçalho fora de um projeto diz para
  abrir o arquivo-fonte dele.

O CMake e o Make executam o código do próprio projeto, então o primeiro build pede que você
[confie na pasta](/docs/trusted-folders), como o Maven e o Cargo fazem. Um
arquivo avulso compilado com `cc` não pergunta nada. Um build que falha não inicia nada.
**Reiniciar** compila de novo, e os argumentos definidos por **Arquivo: Executar com
argumentos…** são passados ao programa.

- **Valores:** `std::string` é lido como o seu texto, e `std::vector` e
  `std::map` se expandem nos seus itens.
- **Uma exceção C++ lançada** para o programa onde foi lançada: o
  [ponto de interrupção de exceção](/docs/debugging-breakpoints#exception-breakpoints) **C++: on throw** vem ativado
  por padrão.
- **Pontos de interrupção**, **passo a passo**, **Inspeções**, a
  [visualização Threads](/docs/debugging-threads#threads-view) e as
  [visualizações Desmontagem e Memória](/docs/debugging-threads#disassembly-and-memory) funcionam.

[Anexar a um processo](/docs/debugging-sessions#attach-to-process) lista os programas C e C++ em execução compilados
com informações de depuração, no Linux, e anexa o CodeLLDB ao que você escolher.
[Abrir core dump](/docs/debugging-sessions#opening-a-core-dump) abre o core de um programa que travou no
CodeLLDB. [Anexar a um programa remoto](/docs/debugging-sessions#attach-to-a-remote-program)
depura um programa sob o `gdbserver` em outra máquina, em um contêiner ou em uma
placa. Com o GDB, **Gravar a execução** permite
[voltar passos](/docs/debugging-values#stepping-backward) pelo que o programa acabou de fazer.

## Instalar o depurador

O CodeLLDB é instalado pelo cartão **Rust, C e C++ (CodeLLDB)** de
**Configurações → Depuração**, como descrito na
[página do Rust](/docs/rust#installing-codelldb). O mesmo cartão tem a chave
**Ativar a depuração C e C++ (CodeLLDB)**, ativada por padrão, e **Depurador de C e
C++**, que escolhe **CodeLLDB** ou **GDB**. O GDB depura pelo seu próprio modo
Debug Adapter Protocol (`gdb -i dap`), que precisa do GDB 14 ou posterior. O Editora
encontra o `gdb` como definido em **Caminho do GDB** no mesmo cartão, senão no PATH; sem
ele, Depurar diz que o GDB não foi encontrado. O GDB não é instalado pelo Editora.

![O seletor Linguagem de Configurações → Depuração em Rust, C e C++ (CodeLLDB), e abaixo dele esse cartão: Ativar a depuração Rust (CodeLLDB) ativado, Ativar a depuração C e C++ (CodeLLDB) ativado, Depurador de C e C++ em CodeLLDB com a dica de que o GDB depura pelo seu próprio modo DAP (GDB 14 ou posterior), um Caminho do GDB vazio, um Caminho do CodeLLDB (codelldb) vazio com Procurar…, e Detectado codelldb: encontrado](/screenshots/docs/debug-settings-cpp.png "O cartão Rust, C e C++: o C e o C++ podem trocar o CodeLLDB pelo GDB.")

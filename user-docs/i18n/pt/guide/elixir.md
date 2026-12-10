---
title: "Elixir"
description: "O ElixirLS para inteligência de código e depuração, a execução de projetos Mix, aplicações Phoenix e testes ExUnit."
source: ebb2422c9752
---

O Elixir recebe inteligência de código e depuração do ElixirLS, servidor e
depurador em um só, e roda com o Mix.

![lib/shelf.ex no editor, um defmodule com o seu moduledoc, e o painel Estrutura listando as funções do módulo Shelf: main, checkout, parse_quantity e as privadas parse_or e format](/screenshots/docs/lang-elixir.png "Um módulo Elixir e o esboço dele no painel Estrutura.")

## Servidor de linguagem

O servidor de linguagem do Elixir é o ElixirLS (veja
[servidores de linguagem](/docs/lsp#servers-are-auto-detected-never-bundled)); ele é
instalado com o depurador, como descrito em [Instalar o
ElixirLS](#installing-elixirls).

Os templates do Phoenix, EEx (`.html.eex`, `.leex`) e HEEx (`.heex`), são
[templates HTML](/docs/html) cujo Elixir é colorido como Elixir, e o mesmo vale para o
Elixir dentro dos sigils `~H` e `~L` de um arquivo Elixir.

## Execução

*Executar arquivo* (`file.run`: `C-c r` no mapa de teclas Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no VS Code) em um projeto Mix (a
pasta mais próxima com um `mix.exs`) executa, na pasta do projeto:

- um arquivo de teste (`…_test.exs`): `mix test` nele;
- outro script (`.exs`): `mix run script.exs`, com o projeto carregado.
  Os próprios arquivos de configuração do Mix, como `mix.exs` e `config/*.exs`, não recebem
  ▶;
- um módulo (`.ex`): o projeto, `mix run` (com `--no-halt` quando a
  aplicação dele inicia uma árvore de supervisão, que roda até você pará-la);
- um módulo de uma aplicação **Phoenix** (`:phoenix` entre as dependências em
  `mix.exs`): o servidor web dela, `mix phx.server`, na porta que a própria
  configuração da aplicação define (4000, a menos que ela diga outra coisa).

O Mix compila o projeto e as dependências dele, o que executa o código delas, então
o Editora pede antes que você [confie na pasta](/docs/trusted-folders).
Um arquivo fora de um projeto Mix roda com `elixir file`.

## Testes

**Executar teste no cursor** (`test.runAtCaret`) em um arquivo de teste executa só o teste ou
o `describe` no cursor (`mix test file:line`), e os resultados preenchem
[Resultados dos testes](/docs/test-runner) teste por teste. Depurar um teste é
descrito em [Depuração](#debugging).

## Depuração

O Elixir é depurado com o ElixirLS (o depurador da extensão ElixirLS do
VS Code), que executa uma tarefa Mix com os módulos do seu projeto sob o
depurador do Erlang. **Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` no mapa de teclas
Emacs, F5 nos mapas de teclas VS Code, CUA e Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA) ou **Depurar arquivo** em um
projeto Mix (uma pasta com um `mix.exs`):

- em um arquivo de teste (`…_test.exs`), executa `mix test` nele. **Depurar teste no cursor**
  (`test.debugAtCaret`) executa só o teste ou o `describe` no cursor
  (`mix test file:line`);
- em outro script (`.exs`), executa-o com o projeto carregado,
  `mix run script.exs`;
- em um módulo (`.ex`), executa o projeto, `mix run` (com `--no-halt` quando a
  aplicação dele inicia uma árvore de supervisão, que roda até você pará-la);
- em um módulo de uma aplicação **Phoenix**, executa o servidor web dela, `mix phx.server`: abra
  uma página no navegador, e um ponto de interrupção em um controller, uma LiveView ou um plug
  para enquanto essa requisição espera. O servidor roda até você pressionar **Parar**.

Os pontos de interrupção param nos módulos e testes do seu projeto, com as variáveis deles.
O ElixirLS só executa tarefas Mix, então um script fora de um projeto Mix não é depurado:
o Editora avisa isso, e *Executar arquivo* o executa com `elixir`. Depurar faz a mesma
pergunta de confiança que Executar arquivo. A primeira execução de depuração de um projeto o compila,
junto com as dependências dele, antes, o que pode levar um minuto ou mais; enquanto isso, a saída do
compilador aparece no console de depuração. Pressionado enquanto o servidor de linguagem do Elixir
ainda está iniciando, Depurar espera por ele primeiro (a barra de status avisa): os dois iniciam
a partir da mesma instalação do ElixirLS, e o depurador do ElixirLS falha quando inicia
ao lado dele. Em uma máquina ocupada, o depurador do ElixirLS às vezes para enquanto
inicia, antes que o seu programa rode (uma condição de corrida no próprio ElixirLS): o Editora o inicia
de novo uma vez, e o console de depuração avisa isso.

## Instalar o ElixirLS

O Editora encontra o ElixirLS como definido no cartão **Elixir (ElixirLS)** de **Configurações →
Depuração** (o `debug_adapter.sh` dele, ou a pasta do release descompactado), senão na
própria instalação, senão na extensão ElixirLS do VS Code. O **Instalar…** do cartão
baixa o ElixirLS 0.31.1, que também é o
[servidor de linguagem](/docs/lsp) do Elixir. O ElixirLS precisa do Elixir e do Erlang no seu `PATH`;
o primeiro início o compila, o que leva um ou dois minutos. O Debian e o Ubuntu
dividem o Erlang em pacotes: o depurador precisa do `erlang-debugger`, e o primeiro
início precisa do `erlang-dev` (`sudo apt install erlang-dev erlang-debugger`).

---
title: "Ruby"
description: "Execução de arquivos Ruby, RSpec, Minitest e Rails, e depuração de Ruby."
source: 00a556192a3c
---

O Ruby recebe inteligência de código do `ruby-lsp`, executa scripts, testes e aplicações web
a partir do gutter, e depura com o rdbg.

## Servidor de linguagem

O servidor de linguagem do Ruby é o `ruby-lsp`. O Editora o encontra no PATH ou o instala
para você; veja [servidores de linguagem](/docs/lsp#servers-are-auto-detected-never-bundled).

Ele só inicia em uma [pasta confiável](/docs/trusted-folders): carrega
todos os add-ons do Ruby LSP (`ruby_lsp/**/addon.rb`) da pasta e executa o Bundler no
`Gemfile` do projeto, ambos código da pasta. Um arquivo Ruby em uma pasta em que você
não confiou avisa isso, com **Confiar na pasta**.

## Execução

<a id="running-ruby-files"></a>*Executar arquivo* (`file.run`: `C-c r` no mapa de teclas Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no VS Code) em um arquivo Ruby executa o que ele é, na pasta do projeto (a mais próxima
com um `Gemfile`) e sob `bundle exec` depois que o bundle estiver instalado:

- um arquivo **RSpec** (`…_spec.rb`) executa `rspec` nele;
- um arquivo **Minitest** (`…_test.rb`, `test_….rb`) executa `bin/rails test` nele
  em uma aplicação Rails, senão `ruby -Itest` nele;
- o `config.ru` ou o `bin/rails` de uma aplicação **Rails** inicia o servidor de
  desenvolvimento da aplicação, `bin/rails server`, na primeira porta livre a partir de 3000;
- outra aplicação **Rack** (Sinatra, Roda, uma aplicação Rack pura: um `config.ru` na
  pasta do projeto) inicia o servidor dela, `rackup`, na primeira porta livre a partir de
  9292, a partir do seu `config.ru`, de um arquivo Ruby no topo do projeto (como o
  `app.rb` do Sinatra) ou de um arquivo em `app/` ou `config/`;
- qualquer outro arquivo com código próprio roda como `ruby file`. Um arquivo só de classes,
  módulos e métodos não recebe ▶.

Um servidor escuta em `127.0.0.1`, e a barra de status cita o endereço dele, como
*Servindo http://127.0.0.1:3000*.

**Depurar arquivo** faz o mesmo sob o depurador (veja
[Depurar Ruby](#debugging)). Pressionado em qualquer arquivo em `app/` ou `config/`
de uma aplicação Rails, como um controller, ou no `app.rb` de uma aplicação Rack, Depurar
serve a aplicação.

![shelf.rb do exemplo Ruby no editor, um marcador de execução na linha 1, o painel Estrutura listando os métodos checkout e parse_quantity, e o painel Executar embaixo com a saída do script e Processo finalizado com código de saída 0](/screenshots/docs/lang-ruby.png "Executar arquivo em um script Ruby: a saída vai para o painel Executar.")

## Testes

**Executar teste no cursor** (`test.runAtCaret`) em um arquivo RSpec ou Minitest executa
só o teste no cursor: no RSpec, o exemplo ou grupo nessa linha
(`rspec file:line`); em uma aplicação Rails, o teste nessa linha
(`bin/rails test file:line`); e no Minitest puro, o `def test_…` ou
`test "…"` em que o cursor está (`-n test_name`). Executar arquivo executa o arquivo inteiro. Os
resultados preenchem [Resultados dos testes](/docs/test-runner).

## Depuração

O Ruby é depurado com o rdbg, o depurador da gem `debug` do Ruby, que o Ruby 3.1
e posteriores trazem. **Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` no
mapa de teclas Emacs, F5 nos mapas de teclas VS Code, CUA e Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA) ou **Depurar
arquivo** executa o arquivo sob o rdbg como [Executar arquivo](#running) o executa, e para nos
seus pontos de interrupção:

- um **script** roda com `ruby` e os argumentos definidos por **Arquivo: Executar com
  argumentos…**;
- um arquivo **RSpec** ou **Minitest** executa os seus testes. **Depurar teste no cursor**
  executa só o teste no cursor: no RSpec, o exemplo ou grupo nessa linha
  (`rspec file:line`); em uma aplicação Rails, o teste nessa linha
  (`bin/rails test file:line`); e no Minitest puro, o `def test_…` ou
  `test "…"` em que o cursor está (`-n test_name`);
- uma aplicação **Rails**: Depurar em um controller, model ou outro arquivo em `app/` ou
  `config/` inicia `bin/rails server`, e cada requisição que você envia para nos
  seus pontos de interrupção. Parar encerra o servidor;
- uma aplicação **Rack** como **Sinatra**: Depurar no `app.rb` dela (ou no `config.ru`)
  inicia o servidor dela com `rackup`, e uma requisição para nas suas rotas da mesma
  forma.

No Ruby 4.0 e posteriores, um servidor executado sob `bundle exec` precisa da gem `debug`
no seu `Gemfile` (`gem "debug", group: :development`; as aplicações Rails já a
listam): o servidor de depuração do rdbg carrega o `irb`, que não é mais uma gem padrão.
Sem ela, o console de depuração mostra a própria mensagem do rdbg pedindo a gem. A saída do programa
chega ao console de depuração. Os
[pontos de interrupção de exceção](/docs/debugging-breakpoints#exception-breakpoints) do Ruby, **Ruby: any raised exception**
e **Ruby: RuntimeError**, vêm desativados por padrão, como no VS Code.

## Instalar o rdbg

O Editora encontra o `rdbg` como definido no cartão **Ruby (rdbg)** de **Configurações →
Depuração**, senão no PATH, senão nas suas próprias pastas de gems (como
`~/.local/share/gem/ruby/*/bin`). O **Instalar…** do cartão executa
`gem install --user-install debug`, que o coloca na sua pasta de gems, já que a
pasta de gems do próprio Ruby do sistema pertence ao root.

Uma configuração `rdbg` do [launch.json](/docs/debugging-sessions#launchjson-configurations) também pode executar um
script sob `bundle exec`, ou se anexar a um programa iniciado com `rdbg --open`.

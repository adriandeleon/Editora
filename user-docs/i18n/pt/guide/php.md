---
title: "PHP"
description: "Executar scripts PHP, aplicações web e testes PHPUnit, e depurar PHP com o Xdebug."
source: 2d13f55a6449
---

O PHP recebe inteligência de código do `phpactor`, executa scripts, aplicações web e testes PHPUnit
a partir do gutter, e depura com o Xdebug.

## Servidor de linguagem

O servidor de linguagem do PHP é o `phpactor`. O Editora o encontra no PATH ou o instala
para você; veja [servidores de linguagem](/docs/lsp#servers-are-auto-detected-never-bundled).

## Execução

<a id="running-php-files"></a>*Executar arquivo* (`file.run`: `C-c r` no mapa de teclas do Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no do VS Code) em um arquivo PHP executa o que ele
é:

- um **script** roda como `php file` na pasta dele;
- o **`index.php`** de uma aplicação web é servido pelo servidor web embutido do PHP na
  pasta dele: `php -S 127.0.0.1:8000 -t public`. É usada a primeira porta livre a partir de 8000,
  e o endereço aparece no console de execução, pronto para clicar;
- o `artisan` ou o `public/index.php` de uma aplicação **Laravel** é servido como
  `php artisan serve` o serve: o servidor embutido em `public/`, com o
  roteador do Laravel. Execute `composer install` antes: o roteador está em `vendor/`;
- um **arquivo de teste PHPUnit** (`…Test.php` com uma classe `TestCase`) executa os testes dele
  com o PHPUnit do projeto (`vendor/bin/phpunit`, senão o `phpunit` do seu
  PATH), na pasta do `phpunit.xml` ou do `composer.json` dele.

**Depurar arquivo** faz o mesmo com o Xdebug (veja
[Depurar PHP](#debugging)). Acionado em um arquivo de classe de uma aplicação web, Depurar
serve a aplicação da qual esse arquivo faz parte.

![shelf.php no editor, o painel Estrutura listando a classe Item e as funções checkout e parseQuantity com os tipos de retorno, e o painel Executar com a saída do script e Processo finalizado com código de saída 0](/screenshots/docs/lang-php.png "Um script PHP executado com Executar arquivo.")

## Testes

**Executar teste no cursor** (`test.runAtCaret`) em um arquivo de teste PHPUnit executa só o
teste em que o cursor está (`--filter`): um método chamado `test…`, ou marcado com `#[Test]`
ou `@test`. Em outro ponto do arquivo, todos os testes dele rodam. Os resultados preenchem
[Resultados dos testes](/docs/test-runner).

## Depuração

O PHP é depurado com o [Xdebug](https://xdebug.org), através do PHP Debug
(vscode-php-debug), o adaptador que o VS Code usa. **Depurar: Iniciar / Continuar**
(`debug.start`: `C-c C-d d` no mapa de teclas do Emacs, F5 nos mapas de teclas do VS Code, CUA e
Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas do IntelliJ IDEA) ou **Depurar arquivo** executa o arquivo como [Executar arquivo](#running)
o executa, com o Xdebug ativado nessa execução, e para nos seus pontos de interrupção:

- um **script** roda com os argumentos definidos por **Arquivo: Executar com argumentos…**;
- uma **aplicação web**: Depurar no `index.php` dela, no `artisan` do Laravel ou em qualquer arquivo de classe
  da aplicação inicia o servidor web embutido do PHP, como faz o *Launch Built-in
  web server* do VS Code. Cada requisição que você envia a ele para nos seus pontos de interrupção e é
  uma thread da sessão. Parar encerra o servidor;
- um **arquivo de teste PHPUnit** executa os testes dele. **Depurar teste no cursor** executa só o
  teste em que o cursor está: um método chamado `test…`, ou marcado com `#[Test]` ou
  `@test`. Em outro ponto do arquivo, todos os testes dele rodam.

A saída do programa chega ao console de depuração. Os [pontos de interrupção de exceção](/docs/debugging-breakpoints#exception-breakpoints)
do PHP (exceções, erros, avisos, notices, depreciações, ou tudo) vêm desativados
por padrão.

O PHP não tem Anexar a um processo: o Xdebug se conecta a um depurador que fica à escuta
dele. **Depurar: Escutar o Xdebug** (`debug.listenXdebug`, também em **Executar ▸ Iniciar e
anexar**) põe o PHP Debug à escuta na porta do Xdebug, 9003, sem um
launch.json. O PHP que você mesmo inicia passa então a parar nos seus pontos de interrupção: uma requisição
ao seu próprio servidor web, ou um script executado com `XDEBUG_SESSION` definida, quando o Xdebug
está configurado para se conectar (`xdebug.mode=debug`, com `xdebug.start_with_request=yes`
ou um gatilho). A sessão fica à escuta até você pará-la. Uma configuração `php` do
[launch.json](/docs/debugging-sessions#launchjson-configurations) sem um
`program`, o *Listen for Xdebug* do VS Code, faz o mesmo com a sua própria porta e os seus
mapeamentos de caminho.

## Instalar o Xdebug e o PHP Debug

O PHP precisa da extensão Xdebug instalada (no Debian e no Ubuntu, o pacote
`php-xdebug`), e o adaptador roda no Node.js 20.18 ou posterior. O Editora
encontra o PHP Debug como definido no cartão **PHP (Xdebug)** de **Configurações → Depuração**
(o `phpDebug.js` dele, ou a pasta da extensão descompactada), senão na sua própria
instalação, senão na extensão PHP Debug do VS Code (`xdebug.php-debug`). O botão
**Instalar…** do cartão baixa o PHP Debug 1.40.2. O Editora não instala o PHP nem o Xdebug.

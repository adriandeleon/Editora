---
title: "C#"
description: "O csharp-ls, testes C# no cursor e a depuração de C# com o netcoredbg."
source: 766d1287bc0e
---

O C# recebe inteligência de código do `csharp-ls`, executa testes com `dotnet test` e
depura com o netcoredbg.

![Program.cs no editor com as suas instruções de nível superior, e o painel Estrutura listando a classe Shelf com os membros WriteLine, ParseQuantity e Run](/screenshots/docs/lang-csharp.png "Um programa C# e o esboço dele no painel Estrutura.")

## Servidor de linguagem

O servidor de linguagem do C# é o `csharp-ls`. O Editora o encontra no PATH ou o instala
para você; veja [servidores de linguagem](/docs/lsp#servers-are-auto-detected-never-bundled).

## Execução

Executar arquivo não executa arquivos C#. Depure um programa C# como descrito em
[Depuração](#debugging), ou execute-o com `dotnet run` no
[terminal](/docs/terminal).

## Testes

**Executar teste no cursor** (`test.runAtCaret`) em um projeto de testes (um que usa
`Microsoft.NET.Test.Sdk`, xUnit, NUnit ou MSTest, o `.csproj` mais próximo acima do
arquivo) executa o método de teste em que o cursor está, ou todos os testes da classe dele quando
o cursor está na classe mas em nenhum teste. Ele executa `dotnet test` com um
`--filter` no nome completo do teste, na pasta do projeto, depois da mesma
pergunta de confiança de um build de depuração (veja abaixo). A saída vai para a janela
**Executar**. Depurar um teste é descrito em [Depuração](#debugging).

## Depuração

O C# é depurado com o [netcoredbg](https://github.com/Samsung/netcoredbg), o
depurador .NET de código aberto. **Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` no mapa de teclas
Emacs, F5 nos mapas de teclas VS Code, CUA e Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA) ou
**Depurar arquivo** no menu de clique direito do editor compila o programa com
`dotnet build` no console de depuração, depois que o Editora salva os arquivos C#
editados do projeto, e então o depura:

- **Em um projeto**, o `.csproj` mais próximo na pasta do arquivo ou acima dela (entre
  vários, o que tem o nome da pasta) é compilado. O MSBuild executa os passos de build
  do próprio projeto, então o primeiro build pede que você
  [confie na pasta](/docs/trusted-folders).
- **Um arquivo `.cs` avulso** é compilado e depurado como uma aplicação baseada em arquivo do .NET 10.
  O build dele pelo SDK lê os `Directory.Build.props` e
  `Directory.Build.targets` das pastas acima dele, que também são código, então ele
  pede a mesma confiança antes.

Recusar a pergunta de confiança não compila nem executa nada. O programa roda no `dotnet` na pasta do projeto, com os argumentos definidos por
**Arquivo: Executar com argumentos…**; a saída dele chega ao console de depuração. Uma
exceção que o seu código não trata o para, como no Visual Studio: o
[ponto de interrupção de exceção](/docs/debugging-breakpoints#exception-breakpoints) **C#:
user-unhandled exceptions** vem ativado
por padrão, e **C#: all exceptions** para em cada lançamento.

O netcoredbg não registra os [logpoints](/docs/debugging-breakpoints#logpoints) sozinho, então o Editora os registra:
o programa pausa brevemente a cada acerto enquanto a mensagem é escrita no
console de depuração.

**Depurar teste no cursor** (`test.debugAtCaret`) em um projeto de testes (um que usa
`Microsoft.NET.Test.Sdk`, xUnit, NUnit ou MSTest) executa o teste em que o cursor
está, ou todos os testes da classe dele quando o cursor está na classe mas em nenhum teste,
com `dotnet test` no console de depuração. O host de testes espera por um depurador,
o netcoredbg se anexa a ele, e o teste roda sob o depurador, então os
pontos de interrupção dele param com os valores do teste. Um teste é um método marcado com `[Fact]`,
`[Theory]`, `[Test]`, `[TestCase]`, `[TestMethod]` ou `[DataTestMethod]`, também
em uma classe de teste aninhada. O projeto é compilado como acima, depois da mesma pergunta
de confiança. **Parar** encerra a execução do `dotnet test`, assim como fechar a
aba da sessão ou a janela, ou uma anexação que falha; **Reiniciar** executa o mesmo
teste de novo.

Anexar a um programa .NET em execução não é oferecido; uma configuração `coreclr` do
[launch.json](/docs/debugging-sessions#launchjson-configurations) pode se anexar
pelo id do processo.

## Instalar o netcoredbg

O netcoredbg não vem embutido. O Editora o encontra como definido no cartão **C# (netcoredbg)**
de **Configurações → Depuração**, senão na própria instalação, senão na extensão C#
gratuita para editores compatíveis com o VS Code (`muhammad-sammy.csharp`), senão no
PATH. A extensão C# da própria Microsoft traz um depurador licenciado só para as
ferramentas da Microsoft, então o Editora não o usa. O **Instalar…** do cartão baixa o
netcoredbg 3.2.0-1092 e verifica o checksum SHA-256 dele; a Samsung não gera builds para
Macs Intel. O SDK do .NET não é instalado pelo Editora; ele é encontrado no PATH
e em `~/.dotnet`, onde o script de instalação da Microsoft o coloca.

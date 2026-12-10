---
title: "Dart"
description: "Dart e Flutter: inteligência de código do servidor de análise do Dart, Executar arquivo, testes e depuração no próprio depurador do SDK."
source: 204f9d1a622f
---

O Editora conhece o Dart: coloração de sintaxe, comentários, recuo e dobramento, o
painel Estrutura e Ir para símbolo, trechos, um modelo de Novo arquivo e o ícone de
arquivo. O resto vem do SDK do Dart, ou do que vem dentro do Flutter: instale
qualquer um deles e ponha o `dart` (e o `flutter`, para aplicações Flutter) no seu `PATH`.

Um arquivo pertence ao **pacote** da pasta mais próxima acima dele que tenha um
`pubspec.yaml`. Um pacote cujo `pubspec.yaml` depende do SDK do Flutter é uma
**aplicação Flutter**; um que só cita `flutter_test` entre as dependências de desenvolvimento
não é.

## Servidor de linguagem

<a id="code-intelligence"></a>O próprio servidor de análise do Dart (`dart language-server`) é o
[servidor de linguagem](/docs/lsp) do Dart: erros e avisos, autocompletar, navegação,
renomear e formatação. O cartão dele é **Dart** em **Configurações → LSP**;
um comando em branco executa o `dart` do seu `PATH`.

Um `analysis_options.yaml` pode indicar plugins do analisador, que o servidor executa, então
em uma pasta em que você não [confiou](/docs/trusted-folders) o servidor
espera enquanto a pasta tiver um
(veja [Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build)).

## Execução

Um arquivo Dart com um `main` de nível superior tem um ▶ nessa linha. **Executar arquivo**
(`file.run`: `C-c r` no mapa de teclas Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no VS Code) o executa:

- um programa Dart simples com `dart run`, na pasta do pacote dele (ou na própria
  pasta do arquivo, fora de um pacote);
- um arquivo de uma aplicação Flutter com `flutter run -t`, na pasta da aplicação, na
  área de trabalho deste computador (`linux`, `macos` ou `windows`), ou no dispositivo indicado
  em **Dispositivo Flutter** no cartão Dart de **Configurações → Depuração**: um id de
  dispositivo como o `flutter devices` o lista, como `chrome` ou um emulador.

Os argumentos definidos por **Arquivo: Executar com argumentos…** vão para o programa. As configurações
de execução Dart executam e depuram da mesma forma.

![bin/shelf_sample.dart no editor com um marcador de execução ao lado de main, o painel Estrutura listando main, e o painel Executar com as linhas de total e de reposição do programa e Processo finalizado com código de saída 0](/screenshots/docs/lang-dart.png "Executar arquivo em um programa Dart.")

## Testes

Um arquivo de teste (`_test.dart`) roda com `dart test`, ou `flutter test` em um
pacote Flutter, e os resultados vão para [Resultados dos testes](/docs/test-runner).
**Executar teste no cursor** (`test.runAtCaret`) executa só o `test`, `testWidgets`
ou `group` em que o cursor está (`--plain-name`); fora deles, todos os testes do
arquivo.

## Depuração

**Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` no mapa de teclas Emacs,
F5 nos mapas de teclas VS Code, CUA e Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA) ou **Depurar arquivo** depura um
arquivo Dart no próprio depurador do SDK: `dart debug_adapter` para um programa Dart,
`flutter debug_adapter` para um arquivo de uma aplicação Flutter, no mesmo dispositivo que
Executar arquivo.

- **Pontos de interrupção**, com condições, e logpoints.
- **Passo a passo**, a **pilha de chamadas**, **Variáveis**, inspeções e hovers.
- **Exceções**: o programa para em uma exceção não capturada, como no VS Code;
  na lista Pontos de interrupção, **Todas as exceções** para em toda exceção lançada.
- As paradas ficam no seu próprio código: as bibliotecas do SDK e de outros pacotes são
  puladas no passo a passo.

**Depurar teste no cursor** em um arquivo `_test.dart` depura o `test`, `testWidgets`
ou `group` em que o cursor está, sozinho, no executor de testes do Dart (ou do Flutter);
fora deles, todos os testes do arquivo.

## Instalação

O SDK do Dart, ou o do Flutter, traz o servidor de linguagem e o depurador: ponha
`dart` (e `flutter`) no seu `PATH`, ou defina os caminhos deles. O cartão Dart de
**Configurações → Depuração**, **Dart e Flutter (dart debug_adapter)**, tem os
campos **Caminho do dart** e **Caminho do flutter** (em branco: o do seu `PATH`),
**Dispositivo Flutter** e **Ativar a depuração Dart e Flutter**. Nem ele nem
o cartão Dart de Configurações → LSP tem um botão Instalar.
O [Doctor](/docs/doctor) tem linhas para `dart` e
`flutter`.

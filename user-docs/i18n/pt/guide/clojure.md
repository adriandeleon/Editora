---
title: Clojure
description: "clojure-lsp, a execução de arquivos Clojure com o Clojure CLI, o Leiningen ou o Babashka, e a depuração de Clojure."
source: bbd802d6db58
---

O Clojure recebe inteligência de código do `clojure-lsp`, executa arquivos com o Clojure CLI, o Leiningen ou o Babashka, e depura com o depurador Java.

![src/shelf/core.clj no editor com um marcador de execução no form ns, e o painel Estrutura listando o namespace shelf.core, items, checkout e parse-quantity com os vetores de argumentos](/screenshots/docs/lang-clojure.png "Um namespace Clojure e o esboço dele no painel Estrutura.")

## Servidor de linguagem

O servidor Clojure é o clojure-lsp. O Editora usa o `clojure-lsp` do seu `PATH`,
ou instala a sua própria cópia pelo cartão do servidor em Configurações → LSP, pelo banner em um
arquivo Clojure, ou com **Instalar: servidor de linguagem…**. A instalação é o build nativo
para a sua plataforma (Linux e macOS em x64 e arm64, Windows em x64), fixado em
uma versão e verificado com o SHA-256 dela.

Ele serve arquivos `.clj`, `.cljs`, `.cljc` e `.edn` com os diagnósticos do clj-kondo,
autocompletar, hover, ir para a definição, referências, renomear, ações de código, o
esboço e formatação. Para resolver as dependências do projeto, ele pede o classpath à
própria ferramenta do projeto (`clojure -Spath`, `lein classpath`,
`bb print-deps` ou `npx shadow-cljs classpath`), que ele encontra no mesmo
`PATH` que o Editora dá a todos os servidores de linguagem. Sem essa ferramenta, ele continua funcionando com
os arquivos do próprio projeto. Em uma pasta em que você não confiou, um `project.clj`,
`build.boot`, `shadow-cljs.edn` ou `.lsp/config.edn` faz o servidor esperar até você confiar nela
(veja [Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build)).

Roda um servidor por raiz de projeto: a pasta com um `deps.edn`, `project.clj`,
`bb.edn`, `shadow-cljs.edn` ou `build.boot` ou, senão, o repositório. Qualquer um desses
arquivos na raiz de um projeto também faz o [Doctor](/docs/doctor)
esperar o servidor Clojure.

## Execução

<a id="running-clojure-files"></a>Um arquivo Clojure roda com uma de três ferramentas, escolhida pelo arquivo e pelo
projeto dele, a pasta mais próxima acima dele com um `deps.edn`, `project.clj` ou
`bb.edn`:

| O arquivo | Roda como |
| --- | --- |
| um namespace com `-main` em um projeto `deps.edn` | `clojure -M -m my-app.core`, na pasta do projeto |
| um namespace com `-main` em um projeto `project.clj` | `lein run -m my-app.core`, na pasta do projeto |
| um namespace com `-main` sem projeto | `clojure -M -m hello`, com a pasta do arquivo no classpath |
| qualquer outro arquivo `.clj` ou `.cljc` | um script: `clojure -M <file>` (ou `lein run -m clojure.main <file>`) |
| um arquivo `.bb`, um script `#!/usr/bin/env bb`, ou qualquer arquivo de um projeto que só tem um `bb.edn` | `bb <file>` |

Um namespace só roda por `-m` quando o nome dele corresponde ao caminho, como
`my-app.core` em `src/my_app/core.clj`, para que a ferramenta consiga encontrá-lo no
classpath. Um namespace fora de `src` é adicionado a ele para a execução. Um projeto com
um `deps.edn` e um `project.clj` roda com o Clojure CLI.

Uma execução em uma pasta de projeto carrega o arquivo do próprio projeto, que pode executar código
próprio: o Leiningen avalia o `project.clj` e os plugins dele, um alias do `deps.edn`
pode adicionar opções da JVM como um `-javaagent`, e o Babashka lê o `bb.edn`. Por isso
Executar e Depurar em um arquivo de um projeto assim primeiro pedem que você
[confie na pasta](/docs/trusted-folders), como faz a
[janela de tarefas](/docs/build-tools#clojure) da ferramenta; recusar não executa nada, e
Repetir pergunta de novo se você revogou a confiança desde então. Um arquivo sem projeto roda
sem perguntar.

O Clojure CLI e o Leiningen rodam no JDK escolhido em Configurações para builds e
execuções. Desde o Clojure 1.10.1, o CLI escreve o stack trace de uma exceção não capturada
em um arquivo temporário e imprime só um resumo; Executar define
`clojure.main.report=stderr`, então o relatório inteiro fica no console de execução e os
frames dele são links.

O Editora encontra `clojure`, `lein` e `bb` no seu `PATH`. Quando falta aquele de que um arquivo
precisa, Executar avisa isso em vez de iniciar alguma coisa. No Windows, o
Clojure CLI funciona melhor no WSL; veja
[Executar em um contêiner ou no WSL](/docs/run-debug#running-in-a-container-or-wsl).

O comando `clojure` do pacote `clojure` do Debian e do Ubuntu (e
do Fedora) não é o Clojure CLI: ele só inicia o `clojure.main`, sem `-M`,
sem bibliotecas do `deps.edn` e sem aliases. Onde esse for o `clojure` do seu
`PATH`, Executar e Depurar iniciam o arquivo no `java` com o jar do Clojure desse pacote
e o `clojure.main` (`java -cp <jar>:src clojure.main -m my-app.core`),
e a barra de status avisa isso. Um projeto `deps.edn` que lista bibliotecas não pode
rodar assim, e Executar diz o que instalar. O Doctor sinaliza um `clojure` assim em
Ferramentas de compilação. Para ter o CLI de verdade, siga
[Install Clojure](https://clojure.org/guides/install_clojure).

## Testes

Os testes Clojure rodam a partir da [janela Clojure CLI, Leiningen ou
Babashka](/docs/build-tools#clojure), como o alias `-M:test` ou `lein test`.
A saída deles fica no console Saída, já que a janela
[Resultados dos testes](/docs/test-runner) não lê a saída dos executores de testes
Clojure, e um arquivo de teste Clojure não tem ▶ por teste.

## Depuração

O Clojure é depurado pelo mesmo depurador embutido que o Groovy, sem nada para
instalar. Depurar em um arquivo Clojure o executa como [Executar faz](#running), com
o Clojure CLI ou o Leiningen, e Depurar em uma configuração de execução Script Clojure
usa o arquivo, os argumentos, a pasta, o ambiente, o JDK e os argumentos da JVM
dessa configuração.

- Os **pontos de interrupção** funcionam nas funções de um namespace e nos forms de nível superior
  de um script. O Clojure compila `src/my_app/core.clj` em classes que indicam
  `core.clj` como a fonte delas, e é assim que um ponto de interrupção as encontra.
- O **passo a passo** vai de linha em linha do seu código e passa por cima do
  runtime do Clojure e do `clojure.core`.
- Os **frames** recebem o nome que o Clojure dá à função, como
  `my-app.core/greet` (não a classe `my_app.core$greet`).
- **Variáveis** mostra as variáveis locais de um frame, mantidas vivas durante a função inteira em
  uma sessão (`clojure.compiler.disable-locals-clearing`), então uma variável local ainda pode ser lida
  depois do último uso. Um valor aparece como a classe dele, como `PersistentVector`;
  expanda-o para ver os campos. Nada no programa é chamado para mostrá-lo.
- **Exceções**: uma exceção que sai do seu código sem ser capturada para onde foi
  lançada, ativado por padrão como para o Groovy.

Scripts Babashka não podem ser depurados: o `bb` é um programa nativo, sem JVM a que
o depurador possa se anexar. Depurar avisa isso e não executa nada; execute o script, ou
depure o mesmo código com o Clojure CLI.

O depurador vê as classes em que os seus arquivos foram compilados quando o programa
os carregou. Uma função que você redefine a partir de um REPL é compilada de novo em uma nova
classe, então um ponto de interrupção definido antes da redefinição não para nela, e
o código avaliado em um REPL não tem arquivo em que parar. Condições e mensagens de log
de pontos de interrupção, avaliar expressões e depurar em um host remoto ainda não são
suportados, como para o Groovy.

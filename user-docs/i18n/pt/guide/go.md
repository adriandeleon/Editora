---
title: "Go"
description: "O gopls, a execução de programas e testes Go, e a depuração de Go com o Delve: goroutines, testes e core dumps."
source: 56b0e4955184
---

O Go recebe inteligência de código do `gopls`, executa e testa com o comando `go`,
e depura com o Delve.

## Servidor de linguagem

O servidor de linguagem do Go é o `gopls`. O Editora o encontra no PATH ou o instala
para você; veja [servidores de linguagem](/docs/lsp#servers-are-auto-detected-never-bundled).

## Execução

**Executar arquivo** (`file.run`: `C-c r` no mapa de teclas Emacs, Ctrl+Shift+B (⌘⇧B no macOS) no VS Code) executa um arquivo Go que tem
`package main` e uma `func main()`. O Editora salva o arquivo, e os outros arquivos Go
editados do módulo, e então compila o programa com `go build` na pasta de cache dele
e o executa na pasta do arquivo:

- Um arquivo de um módulo (um `go.mod` na pasta dele ou acima) compila o seu
  **pacote**, como `go run .` faz.
- Um arquivo fora de qualquer módulo é compilado sozinho, como `go run file.go` faz.

O comando de build e a saída do programa aparecem em tempo real na janela **Executar**.
**Arquivo: Executar com argumentos…** (`file.runWithArgs`) pede os argumentos
do programa; eles são guardados para esse arquivo e usados por todos os Executar arquivo seguintes.
**Executar: repetir última** compila e executa de novo. Os builds Go não pedem que você
[confie na pasta](/docs/trusted-folders). Um arquivo em um
[host remoto](/docs/remote) não é executado.

## Testes

Em um arquivo `_test.go`, **Executar teste no cursor** (`test.runAtCaret`) compila o
binário de testes do pacote (`go test -c`) e executa a função de teste em que o cursor
está (`-test.run ^Name$ -test.v`), ou todos os testes do pacote quando o cursor
está fora de uma função de teste. Uma função `Benchmark…` roda sozinha como benchmark
(`-test.run ^$ -test.bench ^Name$`). A saída vai para a janela Executar.
**Executar: repetir última** executa o mesmo teste de novo. Executar arquivo em um arquivo `_test.go` executa
os testes do pacote.

**Executar testes** (`test.run`) em um módulo Go executa `go test -json ./...` e preenche
a janela [Resultados dos testes](/docs/test-runner), onde os testes que falharam
podem ser executados de novo. Depurar um teste é descrito em [Depuração](#debugging).

## Depuração

O Go é depurado com o [Delve](https://github.com/go-delve/delve), o depurador
que a extensão Go do VS Code usa. Depure um arquivo Go com **Depurar: Iniciar / Continuar**
(`debug.start`: `C-c C-d d` no mapa de teclas Emacs, F5 nos mapas de teclas VS Code, CUA e
Sublime Text, Shift+F9 (⌃D no macOS) no mapa de teclas IntelliJ IDEA), ou com
**Depurar arquivo** no menu de clique direito do editor:

- Um arquivo de um módulo (um `go.mod` na pasta dele ou acima) depura o seu
  **pacote**, como `go run .` o executa.
- Um arquivo fora de qualquer módulo é depurado sozinho, como `go run file.go` o executa.
- Em um arquivo `_test.go`, Depurar e **Depurar teste no cursor**
  (`test.debugAtCaret`) executam sozinha a função de teste em que o cursor está
  (uma função `Benchmark…` roda sozinha como benchmark), e todos os testes do
  pacote quando o cursor está fora de uma função de teste.

**Reiniciar** executa o mesmo programa ou teste de novo, onde quer que o cursor esteja
nesse momento. Os argumentos definidos por **Arquivo: Executar com argumentos…** (`file.runWithArgs`)
são passados ao programa, ou ao binário de testes.

O próprio Delve compila o programa, com as otimizações desativadas, usando o `go` que a
[ferramenta de compilação Go](/docs/build-tools) executa. Ele compila a partir dos arquivos no disco, então
Depurar e Reiniciar salvam antes os arquivos Go editados do pacote. O build dele vai para
a pasta temporária, então nenhum arquivo `__debug_bin` fica no seu pacote. A
saída do programa chega ao console de depuração.

- Os **pontos de interrupção** aceitam condições, contagens de acertos e mensagens de log. Uma linha que
  contém só um comentário não aceita nenhum.
- **Passo a passo**, **Variáveis**, **Inspeções**, valores no hover e valores inline
  funcionam. Uma struct, slice ou map se expande nos seus campos ou itens.
- **As goroutines são threads.** A lista de threads da pilha de chamadas e a
  [visualização Threads](/docs/debugging-threads#threads-view) nomeiam cada uma, como
  `[Go 6] main.restock.func1`. O Delve lista no máximo 1024 goroutines. Veja
  [Goroutines](#goroutines) para saber quais são listadas.
- **Um panic** para o programa onde aconteceu. O Delve faz isso sozinho,
  então o Go não tem [pontos de interrupção de exceção](/docs/debugging-breakpoints#exception-breakpoints) a escolher.

![restock.go pausado na linha 16, restocked++, dentro de uma goroutine que restock inicia, com valores inline nas linhas acima, e a janela Depurar embaixo: a visualização Threads listando as goroutines do programa, como [Go 1] sync.runtime_SemacquireWaitGroup, várias runtime.gopark e a main.restock.func1 suspensa, Variáveis com w, mu, restocked e wg, e a saída do programa no console](/screenshots/docs/debug-go-goroutines.png "Um programa Go parado em uma goroutine: cada goroutine é uma thread na visualização Threads.")

[Anexar a um processo](/docs/debugging-sessions#attach-to-process) anexa o Delve a um programa Go que
já está rodando, no Linux e no macOS. Parar deixa esse programa rodando.
[Anexar a um Delve remoto](/docs/debugging-sessions#attach-to-a-remote-go-program) depura um programa Go
sob o servidor headless do Delve (`dlv debug --headless --listen=:2345`) em outra máquina ou em um
contêiner, assim como uma configuração `go` do launch.json com `"mode": "remote"`.
[Abrir core dump](/docs/debugging-sessions#opening-a-core-dump) abre no Delve o core que um programa Go
que travou deixou.

### Goroutines

A visualização Threads lista as goroutines do seu programa. As do próprio runtime, como
os workers do coletor de lixo, o finalizador e o scavenger, ficam de fora.
Uma goroutine iniciada com etiquetas pprof (`pprof.Do`) as mostra no nome:
`[Go 20 job:resize-0] main.worker`.

Clique com o botão direito na visualização Threads para:

- **Ocultar goroutines do runtime** (`debug.toggleRuntimeGoroutines`): desmarque para
  listar de novo as goroutines do runtime.
- **Filtrar goroutines…** (`debug.filterGoroutines`): listar só as goroutines
  que o próprio filtro do Delve mantém, como `-with label job=*`,
  `-without go runtime.*` ou `-with user`. Vazio lista todas as goroutines.

Os dois se aplicam de imediato ao programa em execução e são guardados. Um filtro pode deixar de fora
a goroutine em que o programa parou.

**Goroutines de Go** em **Configurações → Depuração** reúne as mesmas opções:
**Ocultar as goroutines do runtime** (ativado), **Etiquetas pprof nos nomes** (`*` para todas as
etiquetas, ou as chaves a mostrar, como `job, region`; vazio não mostra nenhuma, a partir da
próxima sessão) e **Filtro de goroutines**.

## Instalar o Delve

O Delve não vem embutido. O Editora encontra o `dlv` como definido no cartão **Go (Delve)** de
**Configurações → Depuração**, senão no PATH, senão onde o `go install` o coloca
(`$GOBIN`, `$GOPATH/bin` ou `~/go/bin`), então um Delve instalado enquanto o Editora roda
também é encontrado. O **Instalar…** do cartão executa
`go install github.com/go-delve/delve/cmd/dlv@latest`, que precisa do Go. Sem o
Delve, Depurar diz *O Delve (dlv) não foi encontrado* e como obtê-lo. A chave do
cartão, **Ativar a depuração Go (Delve)**, vem ativada por padrão, e o
[Doctor](/docs/doctor) verifica o Delve.

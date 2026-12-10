---
title: Pontos de interrupção
description: "Pontos de interrupção de linha, condicionais, logpoints, temporários, acionados, de lambda, em linha, de método, de campo e de exceção, e como gerenciá-los, agrupá-los e compartilhá-los."
source: c3e0b7b9a38c
---

Parte de [Depuração](/docs/debugging), que inicia uma sessão, descreve a janela Depurar e lista todos os comandos do depurador.

Os pontos de interrupção ficam em uma faixa do gutter mais à esquerda e são salvos por projeto. Clique
na faixa para definir ou remover um; cada tipo abaixo tem o seu próprio comando e o seu próprio símbolo.

## Editar ponto de interrupção

**Editar ponto de interrupção** (`debug.editBreakpoint`, `C-c C-d e` no mapa de teclas Emacs,
também no menu de contexto de um ponto de interrupção) é um formulário com uma **condição**, uma **contagem de passagens**, uma **mensagem
de registro** (que o transforma em um [logpoint](#logpoints) que registra e nunca suspende), uma
opção **Ativado**, **Remover ao ser atingido**, que o torna um
[ponto de interrupção temporário](#temporary-breakpoints), **Registrar e continuar**,
que o torna um [ponto de interrupção de registro](#recording-breakpoints), **Esperar por**,
que o torna um [ponto de interrupção acionado](#triggered-breakpoints),
**Grupo**, que o coloca em um [grupo](#breakpoint-groups), e três
[filtros](#breakpoint-filters) que o limitam a algumas threads, a alguns chamadores ou a um só
objeto. O título dele indica o arquivo e a linha, como *Editar
ponto de interrupção — Main.java:27*, e o código da linha aparece acima dos campos, já que
o formulário pode cobrir essa linha. A contagem de passagens o faz parar só nessa passagem: `5`
para na quinta. O Python também aceita formas como `>= 3` ou `% 2`; os outros
depuradores aceitam só um número, e a dica do campo diz qual. Um ponto de interrupção
com uma condição ou uma contagem de passagens é desenhado como condicional. Os pontos de interrupção em arquivos
fechados também são respeitados.

![O formulário Editar ponto de interrupção de Shelf.java linha 50 sobre o editor: o código da linha acima dos campos, um campo Condição com item.price() > 1.0 digitado, uma Mensagem de registro vazia, um campo Contagem de passagens cuja dica diz Cada passagem, ou um número: 5 para na quinta, Ativado marcado, Remover ao ser atingido, e os botões Cancelar e OK](/screenshots/docs/edit-breakpoint.png "Editar ponto de interrupção: uma condição, uma contagem de passagens ou uma mensagem de registro que o transforma em logpoint.")

## Pontos de interrupção movidos e não verificados

O depurador pode definir um ponto de interrupção em outra linha que não a que você escolheu: no
Python, um ponto de interrupção em uma linha vazia ou de comentário vai para uma linha próxima com código.
O ponto de interrupção então se move para essa linha, e a barra de status avisa. Se essa linha
já tem um ponto de interrupção, o movido é removido e o que já estava ali,
com a condição dele, é mantido.

Enquanto uma sessão roda, um ponto de interrupção que o depurador **não verificou** (o código dele
ainda não foi carregado, ou a linha não tem código) é desenhado como um anel vazado, com a
explicação do depurador ao passar o mouse. Todo ponto de interrupção fica vazado desde o início da
sessão até o depurador responder, e os marcadores voltam ao normal quando
a sessão termina.

## Gerenciar pontos de interrupção

O símbolo de um ponto de interrupção mostra o tipo dele pela forma e também pela cor: um ponto para um
ponto de interrupção simples, um losango para um logpoint, duas barras "=" para um ponto de interrupção com
uma condição ou uma contagem de passagens, um "1" para um
[ponto de interrupção temporário](#temporary-breakpoints), um λ para um
[ponto de interrupção na lambda](#lambda-breakpoints), roxo com um anel para um
[ponto de interrupção de registro](#recording-breakpoints), uma ampulheta para um
[ponto de interrupção acionado](#triggered-breakpoints), e cinza para um desativado. Os
[pontos de interrupção de método e pontos de vigilância de campo](#method-breakpoints-and-field-watchpoints)
do Java têm marcas próprias na linha do membro deles.
O hover dele indica a condição, a mensagem de registro, a contagem de passagens e o grupo, e diz quando ele está
desativado, é removido ao ser atingido, é registrado no histórico de depuração ou espera por outro
ponto de interrupção. Uma
contagem de passagens para nessa passagem também no Java: `3` para na terceira vez que a linha roda.

Clique com o botão direito em um símbolo para **Editar ponto de interrupção…**, **Ativar ponto de interrupção** ou
**Desativar ponto de interrupção**, **Remover ponto de interrupção**, **Adicionar ponto de interrupção acionado…**,
**Mover ponto de interrupção para um grupo…** e **Pontos de interrupção…**; em uma linha que inicia uma
lambda ou, em JavaScript e TypeScript, uma função, o menu também tem
**Parar na linha** e **Parar na lambda n** (veja
[Pontos de interrupção na lambda](#lambda-breakpoints)). O menu de contexto do editor tem um
submenu **Pontos de interrupção** com todas as ações de ponto de interrupção da linha: Alternar
ponto de interrupção, Alternar ponto de interrupção temporário, Alternar ponto de interrupção de registro, Alternar
ponto de interrupção na lambda em uma linha que inicia uma lambda, Adicionar logpoint, Adicionar ponto de interrupção
acionado, Editar ponto de interrupção, Mover ponto de interrupção para um grupo, Ativar / desativar ponto de
interrupção, e depois Pontos de interrupção… e Silenciar pontos de interrupção. Enquanto o programa está
em pausa, o menu do editor também tem Executar até o cursor,
[Forçar execução até o cursor](/docs/debugging-values#force-run-to-cursor), Mostrar valor no cursor,
[Avaliar expressão](/docs/debugging-values#the-evaluate-window) e Adicionar às inspeções.

Clique na faixa do gutter para alternar um ponto de interrupção; Shift+clique nela para adicionar um
[logpoint](#logpoints). Não é possível definir um ponto de interrupção em uma linha vazia nem em uma linha que só tem um
comentário; a barra de status avisa. Remover um é sempre possível. Uma linha com
só um `}` de fechamento aceita um ponto de interrupção.

Remover um ponto de interrupção que você configurou não pergunta nada: um com uma condição, uma mensagem
de registro, uma contagem de passagens, um grupo ou um filtro, um ponto de interrupção de método ou um ponto de vigilância
de campo com uma condição, ou um
[ponto de interrupção de exceção por tipo](#exception-breakpoints-by-type). A barra de status
diz que ele foi removido, e
[**Editar: Desfazer a última remoção**](/docs/undo-history#undo-last-removal)
(`edit.undoRemoval`, no menu Editar; sem tecla até você atribuir uma) põe o
último de volta como estava, com a condição, o grupo e os filtros dele. Ele faz o
mesmo com uma [inspeção](/docs/debugging-values#watches) e um [valor fixado](/docs/debugging-values#pinned-values). Quando o ponto de interrupção
não pode voltar para onde estava (o arquivo foi fechado, a linha diz outra coisa,
ou há um novo ponto de interrupção nela), ele avisa e não muda nada. Um ponto de interrupção
simples não é guardado: um clique o define de novo.

**Depurar: Pontos de interrupção…** (`C-c C-d l`; Ctrl+Shift+F8 no mapa de teclas IntelliJ,
⇧⌘F8 no macOS) lista todos os pontos de interrupção. Cada linha tem o símbolo do gutter para o tipo dele, o arquivo,
a linha e o código dele, e abaixo deles o que ele faz (a condição ou a mensagem de registro) e
a pasta dele, relativa ao projeto (nenhuma para um arquivo na raiz do projeto), ou com
a sua pasta pessoal abreviada como `~`. Sem pontos de interrupção, a lista diz como definir
um. Um ponto de interrupção que espera por outro diz qual, como *Espera até
shelf.js:12 ser atingido*, e um que está em um [grupo](#breakpoint-groups) o indica, como
*Grupo: checkout*. Digite para filtrá-la, por arquivo, código ou nome de grupo; Enter salta
para o ponto de interrupção selecionado, Alt+E o ativa ou desativa, Alt+D o remove,
Alt+G ativa ou desativa o grupo inteiro dele, e Alt+M silencia todos. Essas teclas são
da própria lista em todos os mapas de teclas: no Emacs, Alt+G aqui não inicia as teclas de navegação
`M-g`. Os
[pontos de interrupção de método e pontos de vigilância de campo](#method-breakpoints-and-field-watchpoints)
do Java aparecem depois dos pontos de interrupção de linha.

**Depurar: Silenciar pontos de interrupção** (`C-c C-d m`) desliga todos os pontos de interrupção sem
removê-los, até você executá-lo de novo. Ele também impede que os pontos de interrupção de exceção
parem o programa; as suas escolhas de capturadas e não capturadas voltam quando você o
desliga. Enquanto os pontos de interrupção estão silenciados, todos os símbolos ficam esmaecidos, o hover de um símbolo diz
que nenhum deles para o programa, Silenciar pontos de interrupção fica marcado em
Executar ▸ Pontos de interrupção, e a linha de estado da janela Depurar diz "pontos de interrupção silenciados".
O Editora guarda a escolha para cada projeto, então um projeto silenciado continua silenciado
quando você o abre de novo. **Depurar: Ativar / desativar ponto de interrupção** (`C-c C-d t`)
alterna o ponto de interrupção da linha do cursor. Esses comandos estão em
**Executar ▸ Pontos de interrupção**.

## Logpoints

Um logpoint registra uma mensagem cada vez que a linha dele roda, e o programa continua
sem parar, como um `print` que você não precisa adicionar ao código e remover
depois. O IntelliJ IDEA os chama de pontos de interrupção sem suspensão com uma mensagem de registro,
e o VS Code os chama de logpoints.

Para adicionar um em um só passo, faça **Shift+clique** no gutter de pontos de interrupção na linha,
como no IntelliJ, ou execute **Depurar: Adicionar logpoint…** (`debug.addLogpoint`;
`C-c C-d g` no mapa de teclas Emacs) na linha do cursor. Ele também está no submenu
**Pontos de interrupção** do menu de contexto do editor e em **Executar ▸ Pontos de interrupção**. Um pequeno formulário,
*Adicionar logpoint* com o arquivo e a linha no título, pede só a
**Mensagem de registro**. Coloque uma expressão entre chaves para incluir o valor dela:
`{item.name}: total = {total}`. Enquanto o programa está em pausa, o campo completa
a `{expression}` no cursor, como faz o formulário completo
[Editar ponto de interrupção](#edit-breakpoint).

![O formulário Adicionar logpoint — shelf.js:13 sobre o editor: o código da linha total += subtotal; acima de um campo Mensagem de registro com {item.name}: total = {total}, uma dica de que ela é registrada cada vez que a linha roda e o programa não suspende, e os botões Cancelar e OK](/screenshots/docs/debug-add-logpoint.png "Adicionar logpoint pede só a mensagem; as chaves incluem um valor.")

OK transforma a linha em um logpoint, desenhado como um losango azul, e a barra de status diz que
ele registra e nunca suspende. OK fica acinzentado enquanto a mensagem está vazia, então o
formulário nunca deixa um ponto de interrupção que para o programa; Cancelar não adiciona nada.
Em uma linha que já tem um ponto de interrupção, o formulário abre com a mensagem
atual dele, e OK muda só a mensagem: a condição e a contagem de passagens permanecem.
Uma linha sem código é recusada, como para um ponto de interrupção. Um clique simples no
gutter ainda alterna um ponto de interrupção comum.

Cada vez que a linha roda, a mensagem, com os valores preenchidos, aparece no
console da janela Depurar. Uma condição ou uma contagem de passagens, definida em
**Editar ponto de interrupção**, decide quais execuções da linha registram.

Uma mensagem também pode dizer onde rodou, com os tokens de tracepoint do Visual Studio:
`$FUNCTION` para a função ou o método, `$CALLER` para o que o chamou,
`$CALLSTACK` para a pilha de chamadas inteira (um quadro por linha, abaixo da mensagem),
e `$TID` e `$TNAME` para o id e o nome da thread, como em
`total = {total} in $FUNCTION, called from $CALLER`. Nenhum depurador conhece esses
tokens, então um logpoint que usa um deles pausa o programa brevemente a cada passagem
enquanto o Editora escreve a mensagem, e depois o deixa continuar.

![Uma sessão JavaScript pausada na linha 20 de shelf.js, o losango azul do logpoint na linha 13, e o console da janela Depurar mostrando quatro linhas registradas: 'Pencil': total = 0, 'Notebook': total = 4.800000000000001, 'Stapler': total = 13.05 e 'Marker': total = 21.950000000000003](/screenshots/docs/debug-logpoint-console.png "Cada passagem pelo laço registra uma linha no console; o programa nunca parou ali.")

O depurador JVM próprio do Editora, que depura scripts [Groovy](/docs/groovy#debugging),
[Kotlin](/docs/kotlin#debugging), [Clojure](/docs/clojure#debugging) e
[Scala](/docs/scala#debugging), ainda não suporta logpoints: um
logpoint ali não é definido, e o hover dele diz por quê. O netcoredbg, o depurador de C#, não os registra por conta própria, então
o Editora faz isso: a cada passagem o programa pausa brevemente, cada `{expression}` é
avaliada onde ele parou, a mensagem é escrita no console de depuração, e
o programa continua. O editor não é levado até a linha, e a parada não é
guardada no [Histórico de depuração](/docs/debugging-threads#debug-history).

## Pontos de interrupção temporários

Um ponto de interrupção temporário é removido assim que o programa para nele, então ele para
o programa só uma vez. **Depurar: Alternar ponto de interrupção temporário**
(`C-c C-d 1`; Ctrl+Alt+Shift+F8 no mapa de teclas IntelliJ, ⌥⇧⌘F8 no macOS) age
na linha do cursor:

- em uma linha sem ponto de interrupção, adiciona um temporário;
- em uma linha com um ponto de interrupção comum, torna esse ponto de interrupção temporário,
  mantendo a condição e a contagem de passagens dele;
- em uma linha com um ponto de interrupção temporário, o remove.

O comando também está em **Executar ▸ Pontos de interrupção** e no submenu
**Pontos de interrupção** do menu de contexto do editor. Em **Editar ponto de interrupção**, **Remover ao ser atingido** transforma qualquer ponto de interrupção em um
temporário, ou o contrário.

O ponto de um ponto de interrupção temporário leva um "1" (um com uma condição ou uma contagem de passagens
mostra as barras "=" no lugar), e o hover dele e a linha dele em **Depurar: Pontos de interrupção…**
dizem *Removido ao ser atingido*. Quando o programa para nele, o Editora o remove, também
da sessão em execução, e a barra de status diz *Ponto de interrupção temporário da linha
N atingido e removido.* Um ponto de interrupção temporário com uma condição ou uma contagem de passagens só é
removido quando realmente para o programa. Um logpoint nunca para o
programa, então nunca é removido.

## Pontos de interrupção de registro

Um ponto de interrupção de registro guarda uma parada em vez de ficar parado. Cada vez que ele
é atingido, o [Histórico de depuração](/docs/debugging-threads#debug-history) guarda essa parada, com a pilha de chamadas,
os valores locais do quadro parado, as suas inspeções e os valores em linha da linha,
e o programa continua na mesma hora. O editor não salta para a linha, e o
console de depuração anota cada uma como *Parada n registrada:* seguida de onde ela foi.
Depois, Anterior, Seguinte e Mostrar histórico do valor leem as paradas registradas como
qualquer outra, então você pode acompanhar como um valor mudou ao longo de muitas passagens de um laço
sem avançar passo a passo por cada uma. É o que fazem os tracepoints do Visual Studio e os
pontos de interrupção sem suspensão do IntelliJ, com os valores guardados em vez de
registrados no log.

**Depurar: Alternar ponto de interrupção de registro** (`debug.toggleRecordingBreakpoint`, em
**Executar ▸ Pontos de interrupção** e no submenu **Pontos de interrupção** do menu de contexto do editor) age
na linha do cursor:

- em uma linha sem ponto de interrupção, adiciona um de registro;
- em uma linha com um ponto de interrupção comum, faz esse ponto de interrupção registrar,
  mantendo a condição e a contagem de passagens dele;
- em uma linha com um ponto de interrupção de registro, o remove.

Em **Editar ponto de interrupção**, **Registrar e continuar** transforma qualquer ponto de interrupção em um
de registro, ou o contrário. Um ponto de interrupção de registro é desenhado em roxo com um anel,
e o hover dele diz *Registrado no histórico de depuração; o programa continua*. Uma
condição ou uma contagem de passagens ainda decide quando ele registra. Um logpoint nunca para
o programa, então não registra nada.

Uma sessão registra no máximo 500 paradas. Depois disso, um ponto de interrupção de registro para
o programa como um comum faz, e a barra de status diz por quê. Ele também
para como de costume quando o histórico de depuração está desativado em **Configurações → Depuração →
Histórico**, já que não há onde guardar a parada.

## Pontos de interrupção acionados

Um ponto de interrupção acionado espera até outro ponto de interrupção ser atingido. Até lá ele
não para o programa; a partir daí ele para como qualquer outro ponto de interrupção,
pelo resto dessa sessão de depuração. Na sessão seguinte ele espera de novo. Use um
quando uma linha roda com frequência mas só importa depois que outra coisa aconteceu: um
ponto de interrupção em um laço que deve parar só depois que uma determinada requisição
chegou, por exemplo. É o ponto de interrupção acionado do VS Code, o
*Disable until hitting the following breakpoint* do IntelliJ IDEA e o *Only
enable when the following breakpoint is hit* do Visual Studio.

**Depurar: Adicionar ponto de interrupção acionado…** (`debug.addTriggeredBreakpoint`) age na
linha do cursor. Ele lista os outros pontos de interrupção de linha, com o arquivo, a linha e o
código deles; escolha aquele pelo qual esperar. A linha recebe um ponto de interrupção se não tiver nenhum,
e um comum mantém a condição e a contagem de passagens dele. O ponto de interrupção pelo qual ele já
espera fica marcado, e escolhê-lo de novo faz o ponto de interrupção parar como
de costume. A lista deixa de fora qualquer ponto de interrupção que espere, diretamente ou por meio de
outros, por este, então dois pontos de interrupção nunca esperam um pelo outro. Sem
outro ponto de interrupção pelo qual esperar, a barra de status pede que você defina esse primeiro. O
comando está na paleta, em **Executar ▸ Pontos de interrupção**, no submenu
**Pontos de interrupção** do menu de contexto do editor e no menu do gutter de um ponto de interrupção. Em **Editar
ponto de interrupção**, o campo **Esperar por** faz o mesmo; escolha *Nenhum outro
ponto de interrupção* para parar de esperar.

![shelf.js com pontos de interrupção nas linhas 12 e 13 e, na linha 21, um ponto de interrupção com uma ampulheta; sobre o editor, a lista Depurar: Adicionar ponto de interrupção acionado… da linha 21 com shelf.js:12 const subtotal = item.price * item.qty; marcado e shelf.js:13 total += subtotal; abaixo dele](/screenshots/docs/debug-triggered-breakpoint.png "Um ponto de interrupção acionado na linha 21 espera pelo da linha 12.")

Um ponto de interrupção acionado leva uma ampulheta no ponto dele, e o hover dele diz
*Espera até shelf.js:12 ser atingido*. Enquanto uma sessão roda e o gatilho dele ainda não
foi atingido, ele é desenhado vazado e o hover dele diz *Em espera: shelf.js:12 ainda não
foi atingido nesta sessão*. Quando o gatilho para o programa, a barra de status
e o console de depuração avisam, como *shelf.js:12 foi atingido: o ponto de interrupção que
espera por ele agora para*. Um [ponto de interrupção de registro](#recording-breakpoints) também pode
ser um gatilho: ele registra a parada e deixa os pontos de interrupção em espera pararem.

A espera é feita pelo Editora, não pelo depurador, então os pontos de interrupção acionados
funcionam com todos os depuradores que o Editora executa, e em arquivos que não estão abertos. Eles são
salvos com os pontos de interrupção do projeto, e o vínculo se mantém quando você edita o arquivo
e as linhas se movem. Se você remover o ponto de interrupção pelo qual ele espera, um ponto de interrupção
acionado vira um comum e para na hora. Só pontos de interrupção de linha podem
ser gatilhos; um [ponto de interrupção de método ou ponto de vigilância
de campo](#method-breakpoints-and-field-watchpoints) não pode.

## Filtros de pontos de interrupção

Um ponto de interrupção em uma linha pela qual passam muitas threads ou chamadores pode ser configurado para parar
só nos que interessam a você, como fazem os filtros de pontos de interrupção do IntelliJ IDEA.
[Editar ponto de interrupção](#edit-breakpoint) tem três campos para isso:

- **Só nas threads:** para só nas threads cujo nome corresponde, como
  `worker-*`.
- **Só quando chamado de:** para só quando a função que chamou esta
  corresponde, como `OrderService.save`.
- **Só no objeto marcado:** para só quando `this` (`self` em Python, Ruby
  e Rust, `$this` em PHP) é o objeto a que você deu essa etiqueta com
  [Marcar objeto](/docs/debugging-values#marking-objects).

Os padrões são separados por vírgulas, `*` e `?` são curingas, `!` antes de um
padrão o exclui, e maiúsculas e minúsculas são ignoradas: `worker-*, !worker-0` é todo
worker menos o primeiro. Um ponto de interrupção com filtros é desenhado como condicional, e
o hover dele e a lista de pontos de interrupção os indicam, como *Só nas threads:
`worker-*`*.

Os filtros são verificados pelo Editora, não pelo depurador, então funcionam com
todas as linguagens. A cada passagem o Editora olha a thread, o chamador e o
objeto, e quando um não corresponde, deixa o programa continuar sem mostrar a
parada. A [contagem de passagens](#edit-breakpoint) e a
[mensagem de registro](#logpoints) de um ponto de interrupção filtrado contam só as passagens que passam pelos filtros.

Para parar em um objeto, marque-o na primeira parada do ponto de interrupção: enquanto nenhum objeto
leva a etiqueta, o filtro de instância deixa passar todas as passagens, e assim que um
a leva, as paradas seguintes são as desse objeto.

## Grupos de pontos de interrupção

Os pontos de interrupção podem ser colocados em grupos com nome, como no IntelliJ IDEA, e um grupo inteiro
pode ser ativado ou desativado de uma vez: os pontos de interrupção de um bug, ou de uma parte do
programa, podem continuar definidos enquanto você trabalha em outra coisa.

**Depurar: Mover ponto de interrupção para um grupo…** (`debug.moveBreakpointToGroup`) pede
o grupo do ponto de interrupção da linha do cursor: escolha um dos grupos existentes,
digite um nome novo, ou deixe em branco para nenhum. Ele está em **Executar ▸ Pontos de interrupção**, no
submenu **Pontos de interrupção** do menu de contexto do editor e no menu do gutter de um ponto de interrupção. Em
uma linha sem ponto de interrupção, a barra de status avisa. Em **Editar ponto de interrupção**,
o campo **Grupo** faz o mesmo.

**Depurar: Ativar ou desativar grupo de pontos de interrupção…** (`debug.toggleBreakpointGroup`)
lista os grupos, cada um com quantos pontos de interrupção tem, marcado (✓) quando todos
eles estão ativados e marcado com – quando só alguns estão. Escolher um grupo ativa todos os
pontos de interrupção dele, ou desativa todos quando todos já estão ativados. Uma sessão em execução é
avisada na hora. Os pontos de interrupção em arquivos que não estão abertos também acompanham, assim como
os pontos de interrupção de método e os pontos de vigilância de campo que entraram em um grupo a partir de
[um arquivo importado](#exporting-and-importing-breakpoints).

Em **Depurar: Pontos de interrupção…**, cada linha indica o grupo dela, digitar o nome de um grupo
lista os pontos de interrupção dele, e Alt+G ativa ou desativa o grupo da linha selecionada.

![A lista Pontos de interrupção sobre shelf.js: shelf.js:12 e shelf.js:13, vazados, marcados como Desativado · Grupo: checkout, e shelf.js:21 marcado como Espera até shelf.js:12 ser atingido · Grupo: report; a linha de teclas termina com Alt+G grupo sim/não e Alt+M silenciar todos](/screenshots/docs/debug-breakpoint-groups.png "A lista Pontos de interrupção com o grupo checkout desativado.")

## Exportar e importar pontos de interrupção

**Depurar: Exportar pontos de interrupção…** (`debug.exportBreakpoints`) grava os seus
pontos de interrupção em um arquivo que você pode guardar, ou compartilhar com um colega, como faz o Export Breakpoints do
Visual Studio. Quando alguns pontos de interrupção estão em grupos, ele primeiro
pergunta se deve gravar todos ou os de um grupo. O arquivo guarda a condição, a mensagem de registro,
a contagem de passagens e as lambdas de cada ponto de interrupção, se ele registra ou
é removido ao ser atingido, o grupo dele e o ponto de interrupção pelo qual ele espera, junto com os
pontos de interrupção de método e os pontos de vigilância de campo. Os arquivos dentro do projeto são gravados
relativos a ele, então o arquivo funciona em outra cópia do projeto. O código de uma
linha em um [arquivo criptografado](/docs/encrypted-files) fica de fora.

**Depurar: Importar pontos de interrupção…** (`debug.importBreakpoints`) define de novo os pontos de interrupção
de um arquivo desses. Cada um vai para a linha em que o código dele está agora, então as edições
feitas desde a exportação não o colocam na linha errada. Uma linha que já tem um
ponto de interrupção mantém o seu, e os pontos de interrupção em arquivos que não existem são
ignorados. A barra de status os conta, como *5 pontos de interrupção importados; 1 já
definidos, 0 em arquivos não encontrados.* Uma sessão em execução recebe os pontos de interrupção importados na
hora, em arquivos abertos e fechados. Um arquivo que não é um arquivo de pontos de interrupção do Editora,
ou um gravado por um Editora mais novo, é recusado, e nada é importado.

Os dois comandos estão em **Executar ▸ Pontos de interrupção** e na paleta.

## Pontos de interrupção na lambda

No Java, um ponto de interrupção de linha para uma vez, quando a linha dele roda, e nunca dentro de uma
lambda nessa linha. Em `items.forEach(x -> System.out.println(x));` ele
para antes de `forEach` ser chamado, não cada vez que o corpo da lambda roda, porque o corpo
roda depois, como código próprio. Um ponto de interrupção na lambda para ali. Em JavaScript
e TypeScript vale o mesmo para arrow functions e expressões de função:
em `items.filter((item) => item.price < 1)`, um ponto de interrupção na lambda para em
`item.price < 1` uma vez para cada item.

**Depurar: Alternar ponto de interrupção na lambda** (`debug.toggleLambdaBreakpoint`) define um
ponto de interrupção que para dentro da lambda em que o cursor está, ou na primeira da
linha do cursor, cada vez que o corpo dela roda, com os parâmetros da lambda em
Variáveis. As teclas dele são Shift+F9 (⇧F9 no macOS) nos mapas de teclas VS Code, CUA e Sublime
Text e `C-c C-d S-l` no mapa de teclas Emacs. Ele está em
**Executar ▸ Pontos de interrupção**, e no submenu **Pontos de interrupção** do menu de contexto do editor em
uma linha que inicia uma lambda.

- Em uma linha sem ponto de interrupção, adiciona um que para só nessa lambda.
- Em uma linha com um ponto de interrupção, adiciona essa lambda aos lugares em que ele para.
- Em uma lambda em que o ponto de interrupção já para, retira a lambda, e
  remove o ponto de interrupção quando ele não para em mais nenhum lugar.

A barra de status diz qual, como *Ponto de interrupção na lambda 1 da linha 12.* Em uma
linha que não inicia nenhuma lambda, ela avisa, e em outras linguagens diz que os pontos de interrupção
na lambda são para arquivos Java, JavaScript e TypeScript.

Clique com o botão direito no ponto de um ponto de interrupção em uma linha com lambdas para escolher onde ele
para, em qualquer combinação: **Parar na linha** (**Depurar: Ativar ou desativar Parar na
linha**, `debug.toggleStopOnLine`, na linha do cursor), e **Parar na lambda 1**,
**Parar na lambda 2**… para cada lambda que a linha inicia, numeradas a partir da esquerda,
cada uma seguida do início da sua lambda.
Pelo menos um fica ativado: sem nenhuma lambda marcada, o ponto de interrupção para na linha
de novo.

![Shelf.java com um ponto de interrupção na linha 56, .filter(item -> item.price() < 1.0), o ponto dele com um λ, e o menu de contexto do ponto: Editar ponto de interrupção…, Desativar ponto de interrupção, Remover ponto de interrupção, Parar na linha desmarcado, Parar na lambda 1: item -> item.price() < 1.0) marcado, e Pontos de interrupção…](/screenshots/docs/debug-lambda-breakpoint.png "Um ponto de interrupção na lambda: o λ no ponto dele, e o menu que escolhe onde ele para.")

Um ponto de interrupção assim leva um λ no ponto dele, e o hover dele diz *Também para na
lambda 1* ou *Só para na lambda 1*. Ele mantém a condição, a contagem de passagens e a
mensagem de registro para cada lugar em que para, e é salvo com os pontos de interrupção do
projeto. As lambdas são guardadas pelo número delas na linha, então editar antes
na linha não as perde; quando a linha não tem mais essa lambda, o
ponto de interrupção para na linha no lugar.

Em JavaScript e TypeScript, as lambdas de uma linha são as arrow functions dela
(incluindo as `async` e as com tipo de retorno TypeScript, como
`async (id): Promise<Item> => …`) e as expressões `function`
que não começam a linha, como um callback passado como
`function (item) { … }`. Uma declaração de função que começa a linha dela não precisa de
ponto de interrupção na lambda: um ponto de interrupção de linha ali já para dentro dela. Arrows dentro de
strings, template literals e comentários não contam. O ponto de interrupção para onde
começa o corpo da função: a expressão depois de `=>`, ou a primeira instrução
dentro das chaves dela.

Java, JavaScript e TypeScript têm pontos de interrupção na lambda. As outras linguagens JVM
e os outros depuradores usam pontos de interrupção de linha.

## Pontos de interrupção em linha

Um ponto de interrupção de linha para onde a linha dele começa. Em `load(); render(items);` ele
para antes de `load()` rodar. Um ponto de interrupção em linha para em uma posição mais adiante
na linha: antes de `render(items)`, depois que `load()` rodou.

**Depurar: alternar ponto de interrupção em linha** (`debug.toggleInlineBreakpoint`) coloca um
no cursor. Ele está no submenu **Pontos de interrupção** do menu de contexto do editor em
arquivos Java, JavaScript e TypeScript, e na paleta de comandos; não tem
tecla própria. Onde ele vai depende do depurador:

- **Durante a depuração com o depurador JavaScript, ou com o depurador Java em uma
  linha que já tem um ponto de interrupção,** o Editora pergunta ao depurador onde a
  linha pode parar. O ponto de interrupção vai para a última dessas posições no cursor ou
  antes dele.
- **Em JavaScript e TypeScript sem depurador rodando,** ele vai para o
  início da palavra no cursor. O depurador o move para o lugar mais próximo em que
  pode parar quando a sessão começa.
- **No Java, com o cursor em uma lambda,** é um
  [ponto de interrupção na lambda](#lambda-breakpoints) nessa lambda.
- **Outras linguagens** precisam de um depurador rodando que diga onde as linhas dele podem
  parar. O depurador do Python e os de Rust/C/C++ (CodeLLDB, GDB) não informam
  colunas, então por enquanto isso é para JavaScript, TypeScript e Java.

Em uma linha sem ponto de interrupção, adiciona um que para só ali. Em uma linha
com um ponto de interrupção, adiciona essa posição aos lugares em que ele para. De novo na mesma
posição, retira a posição, e remove o ponto de interrupção quando ele não
para em mais nenhum lugar. A barra de status diz qual, como
*Ponto de interrupção em linha na linha 12, coluna 9.*

Cada posição mostra um pequeno ponto vermelho no código, cinza enquanto o ponto de interrupção está
desativado. O ponto do ponto de interrupção no gutter leva o λ que os pontos de interrupção na lambda
têm, e o hover dele diz *Também para na coluna 9* ou *Só para na coluna 9*.
As posições são salvas com os pontos de interrupção do projeto. Elas acompanham o que você digita na
linha delas; uma posição depois de uma quebra de linha que você digita ou apaga ali é
descartada.

## Pontos de interrupção de método e pontos de vigilância de campo

No Java, um ponto de interrupção pode estar em um método ou em um campo em vez de em uma linha.

**Depurar: Alternar ponto de interrupção de método** (`debug.toggleMethodBreakpoint`,
`C-c C-d S-m`) para o programa quando o método em que o cursor está é chamado,
antes de o corpo dele rodar. Ele cobre todas as sobrecargas com esse nome nessa classe, mas
não o método em uma subclasse. **Depurar: Alternar ponto de vigilância de campo**
(`debug.toggleFieldWatchpoint`, `C-c C-d S-w`) para o programa quando o
campo declarado na linha do cursor recebe uma atribuição, em qualquer instância da classe.
Execute qualquer um deles de novo no mesmo método ou campo para removê-lo; a barra de status diz
o que foi adicionado ou removido. Os dois estão em **Executar ▸ Pontos de interrupção**. O mapa de teclas
IntelliJ IDEA não tem teclas para eles.

Longe de um método ou campo, eles pedem um pelo nome: a classe, `#`, e o
membro, como `com.example.Order#total` ou `com.example.Order#count`. O
prompt começa com a classe do cursor preenchida. Uma classe aninhada é escrita com
`$`, como em `com.example.Order$Line#price`. `com.example.Order::total` e
`com.example.Order.total()` são lidos do mesmo jeito.

Enquanto o programa está em pausa, **Parar quando o valor mudar** no menu de contexto da árvore
Variáveis (`debug.watchSelectedField`) define um ponto de vigilância de campo no campo que uma linha mostra, como
um campo de `this` ou de um objeto que você expandiu. Uma variável local não pode ser
vigiada, e a barra de status avisa.

Os pontos de interrupção de método e os pontos de vigilância de campo são salvos por projeto com os pontos de interrupção
de linha, e toda sessão Java os recebe. **Depurar: Pontos de interrupção…** os lista
depois dos pontos de interrupção de linha, como *Ponto de interrupção de método* ou *Ponto de vigilância de campo,
para em: atribuição*. Ali Alt+E ativa ou desativa um, Alt+D o remove,
e Enter abre o método ou o campo, encontrado pelo servidor de linguagem Java.
**Silenciar pontos de interrupção** os silencia com os outros, e
[Forçar execução até o cursor](/docs/debugging-values#force-run-to-cursor) passa por eles. Quando um deles para o programa,
a linha de estado da janela Depurar diz *Suspenso ao entrar em um método* ou
*Suspenso em um acesso a um campo*.

Cada um é marcado no gutter na linha de declaração do membro dele, em um arquivo
Java aberto: um ponto com uma seta entrando nele para um ponto de interrupção de método, na linha de
cada sobrecarga em que ele para, e um ponto com um olho para um ponto de vigilância de campo. Uma
marca fica dourada quando o ponto de interrupção tem uma condição ou uma contagem de passagens, cinza quando ele
está desativado, e esmaecida enquanto os pontos de interrupção estão silenciados. Passe o mouse sobre ela para ver o que é,
como o nome do método e *Ponto de interrupção de método*; clique nela para removê-la.
Clique com o botão direito nela para **Desativar ponto de interrupção** ou **Ativar ponto de interrupção**,
**Remover ponto de interrupção de método** ou **Remover ponto de vigilância de campo**, e
**Pontos de interrupção…**. Pelo teclado, **Depurar: Ativar ou desativar os pontos de interrupção
de método da linha** (`debug.toggleMarkedMembersEnabled`) e **Depurar: Remover
os pontos de interrupção de método da linha** (`debug.removeMarkedMembers`) agem sobre as marcas da
linha do cursor. A marca acompanha o membro dela enquanto você edita. Quando uma linha também tem um
ponto de interrupção de linha, o gutter mostra o ponto de interrupção de linha, e um clique em uma linha
sem marca ainda define um ponto de interrupção de linha.

![Shelf.java com a marca de um ponto de vigilância de campo, um ponto com um olho, ao lado da linha 13, private final List\<Item\> items;, e a marca de um ponto de interrupção de método, um ponto com uma seta entrando nele, ao lado da linha 39, Receipt checkout(int limit) {](/screenshots/docs/debug-member-marks.png "Um ponto de vigilância de campo marcado no campo dele e um ponto de interrupção de método no método dele.")

As marcas são colocadas a partir da estrutura do arquivo que o servidor de linguagem Java fornece, então
sem ele não há nenhuma; os pontos de interrupção ainda param o programa. Só o
depurador Java tem pontos de interrupção de método e pontos de vigilância de campo.

## Pontos de interrupção de exceção

**Depurar: Pontos de interrupção de exceções** (`debug.toggleExceptionBreakpoints`) lista
os filtros de exceções do depurador para a linguagem da sessão atual (ou a do
arquivo ativo, quando nenhuma sessão roda). Uma marca de seleção indica os que estão
ativados; escolher um o ativa ou desativa, também durante uma sessão.

| Linguagem | Filtros | Ativados no início |
| --- | --- | --- |
| Python | Exceções lançadas, Exceções não capturadas, Exceções não capturadas no seu código | Exceções não capturadas |
| Java | Exceções capturadas, Exceções não capturadas | nenhum |
| JavaScript | Exceções capturadas, Exceções não capturadas | nenhum |
| Groovy, Kotlin, Clojure, Scala | Exceções capturadas, Exceções não capturadas | Exceções não capturadas |
| Rust | Rust: on panic | Rust: on panic |
| C e C++ (CodeLLDB) | C++: on throw, C++: on catch | C++: on throw |
| C# | C#: user-unhandled exceptions, C#: all exceptions | C#: user-unhandled exceptions |
| Ruby | Ruby: any raised exception, Ruby: RuntimeError | nenhum |
| PHP | PHP: exceptions, errors, warnings, notices, deprecations, everything | nenhum |
| Dart e Flutter | Todas as exceções, Exceções não capturadas | Exceções não capturadas |
| JavaScript no Firefox | Todas as exceções, Exceções não capturadas, Debugger Statements | Debugger Statements |

O Go não tem nenhum para escolher: o Delve para em um panic por conta própria. O depurador do Lua também para
em um erro não capturado por conta própria. Elixir e PowerShell não têm nenhum, e o Bash
não tem exceções.

### Condições de filtros de exceções

Alguns depuradores aceitam uma condição nos seus próprios filtros de exceções: as
Exceções capturadas e Exceções não capturadas do depurador JavaScript, por exemplo.
**Depurar: condição do filtro de exceções…** (`debug.exceptionFilterCondition`)
oferece os filtros do depurador da sessão em execução que aceitam uma e pede
a condição, que o depurador verifica quando uma exceção é lançada: ele
para só quando a condição é verdadeira. O que uma condição pode nomear é próprio do
depurador; o depurador JavaScript chama a exceção de `error`, como em
`error.name === "TypeError"` ou `error.message.includes("timeout")`. O prompt
diz o que o depurador informou ao Editora sobre isso. Dar uma condição a um filtro
que está desativado ativa o filtro; uma condição em branco a apaga. A lista
Pontos de interrupção de exceções mostra a condição de cada filtro depois do nome dele, e as
condições são guardadas com o projeto.

Essa não é a condição de um
[ponto de interrupção de exceção por tipo](#exception-breakpoints-by-type), que o Editora
avalia no quadro que lançou a exceção, para todos os depuradores. Uma condição de filtro é
do depurador, então só os depuradores que oferecem uma a têm, e só depois que uma
sessão começou o Editora consegue saber quais filtros dele aceitam uma.

**Depurar: Parar em exceções capturadas** para onde quer que uma exceção seja lançada,
mesmo uma que o programa captura. **Depurar: Parar em exceções não capturadas** para em
uma exceção que nada captura. Os dois estão em Executar ▸ Pontos de interrupção, marcados quando ativados,
e no menu do botão ⚠ da barra de ferramentas da janela Depurar. Enquanto qualquer um deles está
ativado, o ⚠ é desenhado na cor de destaque, e a dica dele diz quais estão ativados.
Eles agem sobre a linguagem da sessão em execução, ou então sobre a do arquivo ativo, e
o Editora guarda a sua escolha para cada projeto. Para parar só em algumas classes de exceção
Java, liste-as, separadas por vírgulas, em **Pontos de interrupção de exceção: só estas
classes** no cartão Java de **Configurações → Depuração** (por exemplo
java.lang.IllegalStateException). Em branco, os dois param em qualquer exceção.

Em uma parada por exceção, a linha que a lançou é desenhada em vermelho, o
[cartão de exceção](#exception-card) abre abaixo dela, e o tipo e a
mensagem da exceção são a primeira linha de Variáveis.

Uma sessão começa com os filtros que o depurador dela ativa por padrão, então um
programa Python para onde uma exceção não capturada é lançada, com o
tipo e a mensagem da exceção na janela Depurar e na barra de status. No
Python, `sys.exit()` com um código diferente de zero também conta como exceção não capturada;
Continuar então encerra o programa. O Editora guarda a sua escolha para cada linguagem e
cada projeto.

## Pontos de interrupção de exceção por tipo

Para parar só em algumas exceções, indique o tipo delas, como fazem os pontos de interrupção
de exceção do IntelliJ IDEA. **Depurar: Adicionar ponto de interrupção de exceção…**
(`debug.addExceptionBreakpoint`, também em **Executar ▸ Pontos de interrupção**) abre um formulário
com:

- **Tipo de exceção**: um tipo, ou padrões separados por vírgulas. `*` e `?` são
  curingas e `!` antes de um padrão o deixa de fora, então `java.io.*`, `*Error`
  e `!InterruptedException` funcionam. Um padrão corresponde ao tipo completo ou à
  última parte dele, então `KeyError` corresponde ao `KeyError` do Python. Em branco é qualquer tipo.
- **Linguagem**: a linguagem a cujas exceções ele se aplica.
- **Condição** (opcional): uma expressão avaliada onde a exceção foi
  lançada. `KeyError` com `order.id == 42` para no erro desse pedido e
  deixa passar o resto.
- **Ativado**.

Quando o programa está parado em uma exceção, o formulário oferece o tipo dessa
exceção. As subclasses não correspondem sozinhas: indique-as, ou use um padrão
como `*IOException`.

O programa então para só em uma exceção que corresponde; as outras passam.
Uma exceção que nada captura sempre para, e enquanto **Parar em exceções
capturadas** está ativado, todas as exceções param como antes. Se a condição não puder ser
avaliada, o programa para e a barra de status diz por quê.

Os pontos de interrupção de exceção aparecem em **Depurar: Pontos de interrupção de exceções**, depois
dos filtros próprios do depurador. Escolha um para editá-lo, desativá-lo ou removê-lo.
Eles são guardados por projeto, com os outros pontos de interrupção, e funcionam com toda
linguagem cujo depurador para em exceções.

## Cartão de exceção

Quando o programa para em uma exceção, um cartão abre abaixo da linha que a
lançou, uma vez por parada. O título dele diz que tipo de parada é:

- **Exceção não capturada**, em vermelho, para uma exceção que nada captura;
- **Exceção (capturada)** para uma que o programa captura;
- **Exceção** quando o depurador não diz qual. O depurador Java diz
  qual.

Abaixo do título ficam o tipo da exceção e a mensagem dela. Quando o depurador
os envia, o cartão também lista as exceções que a causaram, cada uma em uma
linha **Causada por**, e o stack trace. Os depuradores Python e JavaScript
os enviam; o depurador Java envia só o tipo e a mensagem.

- **Copiar** copia o tipo, a mensagem, as causas e o stack trace; assim
  como **Depurar: Copiar a exceção** (`debug.copyException`).
- **Não parar em exceções capturadas** aparece em uma exceção capturada enquanto
  **Parar em exceções capturadas** está ativado, e o desativa, para que o programa não
  pare mais em exceções que ele captura.

O cartão nunca pega o foco, então o que você digita continua indo para o editor. Esc no editor,
o ✕ do cartão ou um clique em qualquer outro lugar o fecha, assim como Continuar, um passo,
escolher outro quadro na pilha de chamadas, ou o fim da sessão. Ele acompanha a
linha dele quando você rola, e fecha quando a linha sai da tela.

**Depurar: Mostrar exceção** (`debug.showException`, em **Executar ▸ Depurador** enquanto
o programa está em pausa) abre o cartão de novo. Se outro quadro estiver sendo mostrado, ele volta
primeiro ao quadro que lançou a exceção. Quando o programa não parou em uma
exceção, a barra de status avisa.

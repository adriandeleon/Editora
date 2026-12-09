---
title: Executar requisições e respostas
description: "Executar uma requisição ou um arquivo, resultados nas linhas de requisição, a visualização da resposta, requisições com falha, resultados de Executar todas e histórico de requisições."
source: 15b148cf72ec
---

Parte do [Cliente HTTP](/docs/http-client).

| Ação | Comando | Tecla Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Executar a requisição no cursor | `http.runRequest` | `C-c C-c` (ou o ▶ do gutter) | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+R |
| Executar todas as requisições do arquivo | `http.runFile` | `C-c C-r` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+Enter |
| Cancelar a requisição em andamento | `http.cancelRequest` | `C-c C-k` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+K |
| Selecionar ambiente | `http.selectEnvironment` | (paleta, pílula Ambiente ou barra de status) | — |
| Mostrar ou ocultar os resultados após as linhas de requisição | `http.toggleInlineResults` | (paleta) | — |
| Copiar a requisição como um comando curl | `http.copyAsCurl` | (ícone Copiar como cURL) | — |
| Transformar um comando curl da área de transferência em uma requisição | `http.importCurl` | (paleta) | — |
| Abrir o corpo da resposta em uma aba própria | `http.openResponseInTab` | (ícone Abrir em aba) | — |

A coluna **Tecla Emacs** é o mapa de teclas Emacs padrão; **Outros mapas de teclas** dá
as combinações que os mapas de teclas CUA, Sublime Text, VS Code e IntelliJ IDEA atribuem (— onde
nenhum atribui). No macOS eles usam quase sempre ⌘ no lugar de Ctrl; a
[referência de atalhos](/keybindings) lista todos os mapas de teclas.

![Um arquivo .http com uma requisição GET e o manipulador de resposta dela, e o painel de resposta ao lado: um botão Executar, uma pílula de status 200 OK, o seletor de respostas, as abas Corpo, Cabeçalhos, Requisição e Notas, e o corpo JSON formatado](/screenshots/docs/http-response.png "Executar uma requisição: a resposta abre ao lado do arquivo.")

Nos outros mapas de teclas, Executar requisição é `Ctrl+Alt+R`, Executar todas é
`Ctrl+Alt+Shift+Enter` e Cancelar é `Ctrl+Alt+K` (`Option+Cmd+R`,
`Option+Cmd+Shift+Enter` e `Option+Cmd+K` no macOS nos mapas de teclas CUA, Sublime e VS
Code). O cursor pode estar em qualquer lugar da seção de uma requisição, incluindo a
linha `###` dela. **Executar arquivo** e o menu de contexto do editor em um arquivo `.http`
também executam as requisições dele. Enquanto uma requisição roda, o ▶ dela vira um ■; clique nele
para cancelar.

Um arquivo `.http` não precisa estar salvo para enviar requisições. Um sem título usa
os arquivos de ambiente do projeto, e as respostas dele são mantidas quando você o salva. Uma
requisição que precisa da pasta do arquivo (um arquivo de corpo, um destino `>>`, `$dotenv`) não é
enviada até o arquivo ser salvo. As requisições de um arquivo remoto (SFTP) ainda não podem rodar
a partir desta máquina; o Editora avisa em vez de enviá-las.

A resposta aparece como a própria **visualização** do arquivo `.http`, na mesma
alternância Editor / Dividido / Visualização que todo outro tipo de arquivo rico usa, então a resposta
fica ao lado da requisição que a produziu. Executar uma requisição pelo ▶ do gutter
abre a divisão automaticamente, e o modo de exibição é lembrado por arquivo. Alterne
as visualizações com `view.togglePreview` e `view.toggleSplitPreview`, ou com a alternância flutuante
de 3 modos no canto superior direito. Escape na visualização da resposta volta ao
editor, e o corpo, os cabeçalhos e o texto da Requisição respondem às teclas de movimento
e de cópia do seu mapa de teclas (`M-w`, `C-n`, `M->` no Emacs).

## Resultados nas linhas de requisição

Depois que uma requisição roda, a linha do método e da URL dela mostra como foi, depois do
texto: `200 OK · 83 ms · ✗ 1 of 3 tests`, `404 Not Found · 1 ms`,
`Connection refused` ou `Not sent`. O status fica na cor do resultado,
os testes com falha e os erros de script ficam em vermelho, e os testes aprovados aparecem discretos
(`✓ 3 tests`). O ▶ do gutter também assume a cor do resultado: âmbar para um
4xx, vermelho para um 5xx, uma falha ou testes com falha, e a cor de destaque para um 3xx;
um sucesso mantém o ▶ verde.

- Clique em um resultado para mostrar essa resposta (uma visualização Editor passa para Dividido);
  passe o mouse sobre ele para ver quando rodou.
- O texto é desenhado depois da linha, nunca adicionado a ela: não é copiado,
  pesquisado, salvo nem desfeito.
- Os resultados vêm do [histórico](#history) do arquivo, então voltam quando
  você reabre o arquivo. Um resultado fica enquanto a linha do método e da URL estiver igual
  a quando a requisição rodou; edite essa linha e o resultado some. Editar os
  cabeçalhos ou o corpo o mantém.
- Uma requisição cancelada deixa o resultado anterior, já que não é guardada no
  Histórico.

**Mostrar os resultados após cada linha de requisição**, na seção Cliente HTTP de
**Configurações → Web**, os desativa (ativado por padrão), assim como
**HTTP: Alternar os resultados após as linhas de requisição**.

## A visualização da resposta

A visualização da resposta tem uma linha de cabeçalho, uma linha de abas e o conteúdo da aba.

**A linha de cabeçalho** contém **Executar**, com a tecla de Executar ao lado, depois o status
como uma pílula colorida (`200 OK`), o tempo e o tamanho (`32 ms · 44 B`), o
ambiente em que a requisição foi enviada, e o seletor **Histórico**. Passe o mouse sobre o
status para ver a linha de status completa e quando a requisição foi enviada. **Executar** envia
de novo a requisição de onde veio a resposta mostrada, encontrada pelo nome dela (ou pelo
método e pela URL) mesmo que o arquivo tenha mudado desde então; ele vira **Cancelar** enquanto
uma requisição roda.

**As abas** são:

| Aba | O que mostra |
| --- | --- |
| **Corpo** | O corpo da resposta (a aba padrão) |
| **Cabeçalhos** | O protocolo e o status (`HTTP/2 200 OK`), depois os cabeçalhos como uma tabela de nome e valor, com a contagem na aba |
| **Testes** | Os [testes](/docs/http-client-scripts) da requisição, o log dos scripts e qualquer erro; a contagem indica aprovados do total, em vermelho quando um falhou |
| **Requisição** | A requisição como foi enviada, com as variáveis preenchidas, e o endereço em que um redirecionamento terminou |
| **Notas** | Os avisos (variáveis não resolvidas, scripts ignorados, cabeçalhos que não puderam ser enviados, um redirecionamento para outro host que levou cabeçalhos personalizados) e os arquivos que `>>` gravou; a contagem fica âmbar quando há um aviso |

Cabeçalhos, Testes e Notas só aparecem quando têm algo. Uma execução
abre em **Testes** quando um teste ou um script falhou, e em **Corpo** quando a
requisição não teve resposta; os avisos nunca trocam de aba. Fora isso, uma aba que você escolheu
permanece entre execuções enquanto a resposta a tiver. As setas, Home e End movem
entre as abas. Na tabela Cabeçalhos, clique com o botão direito para copiar um valor, um cabeçalho ou todos
eles; a tecla de copiar copia as linhas selecionadas (`http.copyHeaderValue`,
`http.copyAllHeaders`).

**As ações** ficam no fim da faixa de abas como ícones: **Quebrar linhas** (linhas longas do
corpo, `http.toggleResponseWrap`; a aba Requisição sempre quebra), **Copiar como cURL**, **Abrir em aba** e
**Salvar resposta**. As dicas delas mostram as teclas. **Limpar** fica no menu
**⋯**. Em um painel estreito, o seletor Histórico estreita primeiro, depois o tempo e o tamanho
somem, depois o Histórico passa para uma segunda linha; os ícones se recolhem no menu ⋯, e
então as abas mostram só as contagens.

**O corpo** é descomprimido de gzip ou deflate e disposto de acordo com o tipo:

- O JSON é formatado com recuo de 2 espaços, um campo ou elemento de array por
  linha (`"id": 42`), e `[]` / `{}` para os vazios. O NDJSON mostra um valor por
  linha, e **Salvar resposta** e **Abrir em aba** dão a um corpo enviado como
  `application/x-ndjson` a extensão `.jsonl`, então ele abre como
  [JSON Lines](/docs/languages#supported-languages).
- O HTML de uma linha é recuado, um elemento de bloco por linha, com o texto inline mantido
  na linha do bloco dele (`<h1>Not Found</h1>`). `pre`, `script`, `style` e
  comentários são mantidos exatamente; o HTML que o servidor já recuou fica como está.
- O XML de uma linha é recuado.
- Uma imagem é mostrada como figura, com uma legenda (`PNG · 160 × 160 · 858 B`), um
  quadriculado sob os pixels transparentes, e **Ajustar** / **100%**
  (`http.imageFit`, `http.imageActualSize`). Ajustar, o padrão, só
  reduz uma imagem, nunca a amplia.
- Outros corpos binários são resumidos.

A disposição é só para a visualização: **Salvar resposta** e **Abrir em aba** têm o
corpo exatamente como recebido. As respostas acima de 50 MB são cortadas, e a visualização avisa.

**Copiar como cURL** produz um comando para bash ou zsh que pode ser colado com segurança e
reproduz o que foi enviado, incluindo arquivos de corpo, formulários, autenticação Digest e
redirecionamentos, tipos de partes multipart e a versão HTTP, também para uma resposta
restaurada do histórico. **Importar cURL** lê um comando curl da área de transferência
(o "Copy as cURL" de um navegador, `curl.exe` ou uma linha `$ curl` de um README) para o arquivo `.http` ativo, ou para uma nova aba quando
nenhum arquivo `.http` está ativo; as linhas de corpo que o formato não enviaria (a partir de uma linha `>`,
`<>` ou `###`) viram comentários, então um comando colado nunca adiciona um
manipulador. **Salvar resposta** grava o corpo exatamente como
recebido (uma imagem é salva como a imagem); o texto com o status e os cabeçalhos é a
segunda opção no diálogo.

## Antes, durante e depois de uma execução

- **Antes da primeira execução**, e depois de **Limpar**, a aba Corpo diz o que Executar vai
  enviar ("Executar vai enviar **Get a user**", a requisição no cursor), mostra a tecla de
  Executar e lista as requisições do arquivo. Clique em uma, ou vá até ela e pressione Enter,
  para executá-la.
- **Enquanto uma requisição roda**, o status diz "Enviando Get a user… 1.2 s"
  ("Enviando 3 de 10: …" em um Executar todas), com uma fina linha de progresso abaixo da
  linha de cabeçalho. A aba Corpo mostra uma linha **Anterior** ("Anterior: 200 OK ·
  16:42:31 · Get a user") em vez do corpo antigo; clique nela para ver essa resposta.
- **Depois de Cancelar**, o status diz "Cancelado após 4.2 s", a linha Anterior
  volta, e o Histórico mostra essa resposta selecionada.
- **Enquanto uma pergunta de confiança espera** (para [segredos](/docs/http-client#secrets-and-trusted-folders) ou
  [scripts](/docs/http-client-scripts#what-a-handler-may-do)), o painel diz "À espera da sua resposta…",
  sem relógio: nada foi enviado ainda, e o tempo começa quando você responde.
  Cancelar enquanto a pergunta está aberta volta ao que era mostrado antes.

## Quando uma requisição falha

Uma requisição que não teve resposta abre na aba Corpo com um cartão:

- um título que diz o que deu errado: **Ligação recusada**, **Host não encontrado**,
  **Host inacessível**, **Tempo esgotado**, **Problema de certificado**, **A ligação
  segura falhou**, **Ligação fechada**, **Não é um servidor HTTP**, **URL
  inválido**, **Não enviada** ou **O script pré-requisição não foi executado**;
- a explicação, como uma frase que você pode selecionar e copiar, como
  "Ligação recusada — há um servidor escutando em …?";
- **Executar de novo** e **Copiar como cURL** (desativado para uma requisição que nunca foi enviada),
  mais **Mostrar a saída do script** quando um script pré-requisição não rodou.

## Resultados de Executar todas

Depois de um Executar todas, uma lista das requisições dele fica entre a linha de cabeçalho e as
abas.

- **A linha de título** dá o resultado como uma pílula colorida ("3 de 10 falharam",
  "As 10 com sucesso", "Cancelado · 2 de 4 executadas"), "testes falharam em 2 requisições" em
  vermelho quando algum falhou, e quanto tempo a execução levou. **Só falhas** mantém as
  requisições que falharam, não foram enviadas ou tiveram um teste com falha
  (`http.toggleOnlyFailures`), e a seta recolhe a lista.
- **Cada linha** mostra o status (o código, "falhou" ou "não enviada"), o
  nome da requisição com o método e o caminho, o tempo e os testes (`✗ 2/3`,
  `✓ 3` ou `—`).
- **Selecionar uma linha** mostra essa resposta nas abas. A primeira requisição
  com falha, senão a primeira cujos testes falharam, é selecionada quando a execução termina.
  Enter ou um clique duplo vai para a requisição no editor; clique com o botão direito para
  **Executar de novo**, **Copiar como cURL** ou **Ir para a requisição**
  (`http.runSelectedAgain`, `http.goToSelectedRequest`).

A lista ocupa no máximo cerca de 40% do painel e rola sozinha. Ela some
na próxima execução e em **Limpar**. Um Executar todas cancelado mantém e lista as
requisições que tinham terminado.

## Histórico

O seletor **Histórico** na linha de cabeçalho contém as respostas recentes do arquivo,
cada uma com o nome da requisição e a hora. As últimas 10 são salvas na pasta de configuração do
Editora e voltam quando você reabre o arquivo. Os corpos salvos são limitados a 1 MB,
e os valores dos cabeçalhos de credenciais (Authorization, cookies e cabeçalhos com nomes
como tokens, segredos, chaves de API e senhas) são mascarados, assim como qualquer valor que uma
execução leu de `$processEnv`, `$env` ou `$dotenv`. Uma requisição marcada com
`# @no-log` nunca é salva. **HTTP: Mostrar o histórico de respostas…**
(`http.showHistory`) abre o seletor pelo teclado, e **HTTP: Executar de novo a
requisição mostrada** (`http.runShownAgain`) envia a requisição da resposta passada
mostrada. **Limpar**, no menu ⋯ (`http.clearHistory`), esvazia o histórico do
arquivo, incluindo a cópia salva. O histórico acompanha um arquivo renomeado ou movido, é
removido com um arquivo excluído, e é compartilhado por todas as janelas que mostram o arquivo.
**Exportar configuração** só o inclui quando você marca "Incluir o histórico de respostas
HTTP".

Os cookies duram uma execução: Executar todas os compartilha entre as requisições dele, e uma
requisição executada sozinha começa sem nenhum.

---
title: Cliente HTTP
description: "Envie requisições HTTP a partir de arquivos .http e .rest, com ambientes, variáveis e encadeamento de requisições."
source: 4f93c48e1fad
---

Abra um arquivo `.http` ou `.rest` e clique no ▶ verde ao lado de uma requisição para
enviá-la. Ele usa o cliente HTTP embutido do JDK, então não há ferramenta externa para
instalar. O cliente HTTP vem **ativado por padrão**; a opção fica na seção Cliente HTTP
de **Configurações → Web** (ou `view.toggleHttpClient`).

O formato de arquivo é o formato de requisições HTTP da JetBrains, mais um pouco da sintaxe da extensão
REST Client do VS Code (`$dotenv`, `$processEnv`, `$datetime`, `$shared` e
referências `{{name.response…}}`).

## Escrever requisições

Separe as requisições com uma linha `###`. Uma requisição é um método e uma URL seguidos de
cabeçalhos e de um corpo opcional, separado dos cabeçalhos por uma linha em branco:

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **A linha da requisição.** O método pode estar em qualquer caixa (`get` é enviado como `GET`), e
  métodos personalizados como `PROPFIND` ou `QUERY` são enviados como escritos. Uma linha com
  só uma URL é um `GET`. Uma URL sem esquema recebe `http://`, e
  `GET /path` com um cabeçalho `Host:` pega o host desse cabeçalho. Uma query pode
  continuar em linhas recuadas que começam com `?` ou `&`. `HTTP/1.1` ou `HTTP/2` no
  fim da linha escolhe o protocolo; sem isso, as requisições `http://` usam
  HTTP/1.1 e as requisições `https://` negociam HTTP/2.
- **Cabeçalhos.** Uma linha recuada abaixo de um cabeçalho continua o valor dele. Um cabeçalho `Host`
  pode ser definido para chegar a um host virtual pelo IP.
- **Comentários.** Linhas que começam com `#` ou `//` são comentários, inclusive dentro de um corpo:
  elas não são enviadas. Para enviar essas linhas, coloque o corpo em um arquivo e use
  `< ./file` (veja [Encadeamento, corpos e autenticação](#chaining-bodies-and-auth)).
- **Um `{{` literal.** Escreva `\{{` para enviar `{{` como texto (um corpo de template, por exemplo);
  Importar cURL escreve assim cada `{{` de um comando colado, então o texto colado
  nunca lê as suas variáveis.
- **Não suportado.** As requisições `GRAPHQL`, `WEBSOCKET` e `GRPC` são informadas como
  não suportadas e não são enviadas. Os scripts JavaScript pré-requisição (`< {% … %}`) e os
  manipuladores de resposta (`> {% … %}`) rodam: veja
  [Testes HTTP e manipuladores de resposta](/docs/http-client-scripts).

### Diretivas

Linhas de comentário acima da linha da requisição definem opções para essa requisição:

| Diretiva | Efeito |
| --- | --- |
| `# @name login` | Dá nome à requisição, para [encadeamento](#naming-a-request) |
| `# @no-redirect` | Não seguir redirecionamentos |
| `# @no-cookie-jar` | Não enviar nem guardar cookies |
| `# @no-auto-encoding` | Enviar a URL exatamente como escrita |
| `# @no-log` | Deixar a resposta fora do [histórico](/docs/http-client-responses#history) salvo |
| `# @timeout 5 s` | Desistir quando o servidor fica em silêncio por esse tempo |
| `# @connection-timeout 2 s` | Desistir de conectar depois desse tempo |
| `# @assert status == 200` | Testar a resposta (veja [Verificações sem JavaScript](/docs/http-client-scripts#checks-without-javascript)) |
| `# @capture token = $.token` | Guardar um valor da resposta como `{{token}}` |

Os tempos limite aceitam `ms`, `s` ou `m`; um número sozinho é em segundos. Sem eles, uma
conexão tem 15 s, os cabeçalhos da resposta 60 s, e o corpo inteiro 5 minutos.

## Variáveis e ambientes

`{{name}}` é substituído pelo valor de uma variável, na URL, nos cabeçalhos, no corpo e nos
caminhos `>>`. As variáveis vêm de:

- **Linhas `@name = value`** no arquivo. Uma declaração vale para as requisições
  abaixo dela; uma posterior com o mesmo nome assume a partir dali.
- **Ambientes**, definidos em `http-client.env.json`, com os segredos em
  `http-client.private.env.json` (mantenha esse fora do Git). O Editora os lê
  da pasta do arquivo de requisições, ou da pasta mais próxima acima dela, até a raiz do
  projeto aberto, senão até a raiz do repositório Git (ou Mercurial, Subversion) do arquivo;
  fora de um repositório só a própria pasta do arquivo conta. Escolha um como descrito
  em [Escolher um ambiente](#choosing-an-environment); a lista inclui
  ambientes definidos só no arquivo privado. Uma seção `$shared` vale
  para todos os ambientes. O arquivo privado prevalece
  sobre o público, e um ambiente com nome prevalece sobre `$shared`. Objetos
  aninhados são acessados com pontos (`{{client.host.url}}`) ou índices
  (`{{users[0].name}}`), e um valor pode se referir a outro valor do ambiente
  (não às linhas `@var` do arquivo). Os arquivos podem ter comentários `//` e vírgulas
  finais; um que não pode ser lido é indicado no menu de ambientes, nos
  avisos da resposta e nas marcas do editor.
- **Variáveis dinâmicas**: `{{$uuid}}`, `{{$timestamp}}`, `{{$isoTimestamp}}`,
  `{{$randomInt}}` (ou `{{$randomInt 1 10}}`), `{{$random.integer(1, 100)}}`,
  `{{$random.float}}`, `{{$random.alphabetic(8)}}`,
  `{{$random.alphanumeric(8)}}`, `{{$random.hexadecimal(8)}}`,
  `{{$random.email}}`, e `{{$datetime iso8601}}` /
  `{{$localDatetime "DD-MM-YYYY" -1 d}}` com um formato (`iso8601`, `rfc1123`, ou um padrão do Day.js ou do
  Java; no Day.js, coloque o texto literal entre `[brackets]`, já que uma letra desconhecida é
  informada) e um deslocamento opcional (`y`, `M`, `w`, `d`, `h`, `m`, `s`, `ms`).
  `{{$timestamp}}`, `{{$isoTimestamp}}` e `{{$datetime}}` ficam em UTC onde quer que
  você esteja; `{{$localDatetime}}` usa o seu fuso horário.
- **O seu sistema**: `{{$env.NAME}}` ou `{{$processEnv.NAME}}` lê uma
  variável de ambiente, e `{{$dotenv.NAME}}` lê um arquivo `.env` ao lado do
  arquivo de requisições (um arquivo comum de no máximo 1 MB dentro dessa pasta; um link que
  leva para outro lugar não é lido).

Uma variável que não pode ser resolvida (um erro de digitação, nenhum ambiente selecionado, uma requisição
que o arquivo não tem) é sublinhada enquanto você digita; passe o mouse sobre ela para ver o motivo.
Quando um dos ambientes do arquivo a define, uma correção rápida **Usar o ambiente dev**
seleciona esse ambiente: ela fica no menu de contexto e no popup Ações
de código (`lsp.codeActions`), que atende um arquivo `.http` sem um
servidor de linguagem. Com outro ambiente selecionado, o motivo diz quais
ambientes definem a variável. Se você enviar mesmo assim, ela sai como um valor
vazio, e a resposta a lista entre os avisos dela, indicando também esses ambientes.
Digitar `{{` oferece as variáveis disponíveis naquele ponto, as variáveis
dinâmicas, as chaves do arquivo `.env` e `name.response.` para cada requisição do
arquivo.

### Escolher um ambiente

O ambiente é escolhido por arquivo `.http`, desde o momento em que o arquivo abre, então
a primeira execução de um arquivo já sai nele:

- **A pílula Ambiente** fica ao lado da alternância Editor / Dividido / Visualização em todos os modos
  de exibição: "● Ambiente: dev", ou um "Nenhum ambiente" esmaecido. Clique nela para abrir o menu: os
  ambientes do arquivo, **Nenhum ambiente**, qualquer problema ao ler os arquivos de ambiente,
  e **Abrir http-client.env.json** (e o arquivo privado, quando existe).
  Em uma pasta sem arquivo de ambiente, o menu diz que nenhum `http-client.env.json`
  foi encontrado ao lado do arquivo.
- **A barra de status** mostra a mesma escolha ("Ambiente: dev", ou "Nenhum ambiente") para
  o arquivo `.http` ativo; clique nela para abrir o mesmo menu.
- **HTTP: Selecionar ambiente** (`http.selectEnvironment`) abre o menu pelo
  teclado, inclusive antes de qualquer execução. As setas e Enter escolhem; Escape volta
  ao editor.

![environments.http aberto com o menu de ambientes aberto a partir da pílula Ambiente: dev, prod e local, Nenhum ambiente marcado, e Abrir http-client.env.json e Abrir http-client.private.env.json](/screenshots/docs/http-environments.png "O menu da pílula Ambiente: escolha um ambiente, ou abra os arquivos que os definem.")

A escolha é lembrada com o histórico do arquivo, então volta quando você
reabre o arquivo. Cada resposta registra o ambiente em que foi enviada: a
visualização da resposta o mostra ao lado do tempo e do tamanho ("amb. dev"), e o Histórico o
guarda.

### Segredos e pastas confiáveis

Uma requisição que lê `$processEnv`, `$env` ou `$dotenv` (de qualquer forma: diretamente,
por uma linha `@var` ou um valor de ambiente, em um cabeçalho, em um arquivo de corpo `<@` ou
em uma parte multipart `<@`) só roda a partir de uma pasta **confiável**. Em uma pasta em que você
não confiou, o Editora pergunta antes, indicando as variáveis como escritas (nunca os
valores delas) e os hosts para onde a requisição vai, ou que um host é escolhido por uma
resposta anterior; um redirecionamento pode levar a outro host. **Cancelar** é o botão padrão.
Se você recusar, nada que lê um segredo é enviado; em um Executar todas, as requisições
que não leem nenhum ainda saem.
É a mesma confiança que permite que os scripts de build de um projeto rodem, então um projeto
em que você já confiou não é perguntado de novo. As requisições que não leem segredos nunca
geram pergunta.

## Encadeamento, corpos e autenticação

- O **encadeamento de requisições** faz referência à resposta de uma requisição anterior, então um login pode
  passar um token para a próxima chamada. Veja [Dar nome a uma requisição](#naming-a-request).
- Os **corpos** podem ser inline, ou vir de um arquivo: `< ./body.json` envia o arquivo
  como está, e `<@ ./body.json` (ou `<@latin1 ./body.json`) preenche antes as
  `{{variables}}` dele. O caminho também pode usar variáveis (`< ./fixtures/{{env}}.json`). Os corpos de texto são codificados no charset que o
  cabeçalho `Content-Type` indica (UTF-8 se nenhum).
- Os corpos de formulário **multipart** aceitam partes inline e partes `< ./file`, e preenchem
  variáveis nos cabeçalhos das partes e nos caminhos de arquivo. As partes de arquivo são transmitidas do disco,
  então um upload grande não é lido para a memória. As URLs são codificadas com percent-encoding automaticamente, incluindo emojis e
  nomes de host não ASCII. Os arquivos de corpo e os destinos `>>` ficam dentro da
  pasta da requisição; um link simbólico que leva para fora dela é recusado.
- Atalho de **autenticação Basic / Digest**: `Authorization: Basic user password` é
  codificado para você, e `Authorization: Digest user password` responde ao
  desafio do servidor (MD5, SHA-256 ou SHA-512-256). A senha pode conter
  espaços.

### Dar nome a uma requisição

Uma requisição posterior se refere a uma anterior pelo nome, como
`{{name.response.body.$.path}}`, `{{name.response.headers.Header-Name}}` ou
`{{name.response.status}}`. Uma requisição recebe o nome de uma de duas formas:

- Um comentário `# @name login` (ou `// @name login`) em qualquer lugar da seção da
  requisição antes da linha da requisição, quer o separador `###` acima dela
  tenha um título ou não.
- O `### Title` dela, quando a requisição não tem `@name`. Um `@name` tem precedência
  sobre o título.

```http
### Sign in
# @name login
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{login.response.body.$.token}}
```

Cada arquivo `.http` guarda as respostas das suas execuções enquanto está aberto, então você pode
executar `Sign in` uma vez e depois executar `Fetch the profile` sozinha. Executar o
arquivo inteiro (`http.runFile`) envia as requisições em ordem, então cada uma pode se referir
às anteriores. As respostas capturadas são limpas quando você escolhe outro
ambiente ou fecha o arquivo. Uma referência a uma requisição que não rodou, ou que
falhou, é listada nos avisos da resposta.

### Salvar uma resposta em um arquivo

Uma linha `>>` depois de uma requisição grava o corpo da resposta em um arquivo na pasta
da requisição; o caminho pode usar `{{variables}}`. As duas formas diferem no que fazem
quando o arquivo já existe:

- `>> file.json` nunca mexe em um arquivo existente: ela grava `file-1.json`, depois
  `file-2.json`, e assim por diante.
- `>>! file` substitui um arquivo existente, mas só com uma resposta completa e bem-sucedida.
  Um status de erro, ou um corpo que foi cortado, deixa o arquivo como
  está. Antes de substituir, o Editora registra o conteúdo anterior no
  [Histórico local](/docs/local-history) (*Antes de uma resposta HTTP*), e não mexe no arquivo quando ele
  está aberto no editor com alterações não salvas.

A aba **Notas** da resposta informa o que aconteceu com cada destino: quais arquivos
foram gravados ou substituídos, e quais não foram e por quê.

## Pela linha de comando

`editora http api.http` executa as requisições de um arquivo sem janela, como Executar todas
faz, e imprime cada resposta e cada resultado de teste, para CI e scripts. As
opções dele escolhem o ambiente, definem variáveis e gravam um relatório JUnit XML;
ele sai com 1 quando uma requisição ou um teste falha. Veja
[Executar arquivos .http](/docs/cli#running-http-files).

## Mais sobre o cliente HTTP

- [Testes HTTP e manipuladores de resposta](/docs/http-client-scripts): verificações sem JavaScript, manipuladores de resposta e scripts pré-requisição, como depurá-los, variáveis de sessão e o que um manipulador pode fazer.
- [Executar requisições e respostas](/docs/http-client-responses): executar uma requisição ou um arquivo, resultados nas linhas de requisição, a visualização da resposta, requisições com falha, resultados de Executar todas e histórico de requisições.

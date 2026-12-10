---
title: Testes HTTP e manipuladores de resposta
description: "Verificações sem JavaScript, manipuladores de resposta e scripts pré-requisição, como depurá-los, variáveis de sessão e o que um manipulador pode fazer."
source: 8946404cd642
---

Parte do [Cliente HTTP](/docs/http-client).

Uma requisição pode testar a resposta dela e guardar valores dela para requisições posteriores,
com linhas `# @assert` e `# @capture` ou com um manipulador de resposta JavaScript.
Cada teste aparece na aba **Testes** da visualização da resposta, com ✓ ou ✗ e o motivo da
falha. A contagem da aba indica aprovados do total (`2/3`), em vermelho quando um teste falhou,
e uma execução com um teste com falha abre nessa aba. A linha da requisição no editor
também mostra o resultado (veja [Resultados nas linhas de requisição](/docs/http-client-responses#results-on-the-request-lines)).

## Verificações sem JavaScript

As linhas `# @assert` e `# @capture` ficam acima da linha da requisição, com as outras
[diretivas](/docs/http-client#directives). Elas não precisam nem do Node.js nem de uma pasta confiável:

```http
### Sign in
# @assert status == 200
# @assert header Content-Type contains json
# @assert $.user.id == 7
# @assert $.token exists
# @capture token = $.token
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{token}}
```

Um `@assert` lê um destes itens da resposta:

- `status`, ou `time` (milissegundos);
- `header Name` (o primeiro valor; os nomes não diferenciam maiúsculas e minúsculas);
- `body` (o texto);
- um JSONPath em um corpo JSON: `$.user.id`, `$.items[0].name`, `$["a b"]`.

Ele o compara com `==`, `!=`, `<`, `<=`, `>` ou `>=` (como números quando os dois
lados são números, senão como texto), `contains` (texto, ou um elemento de um
array), `matches` (uma expressão regular encontrada em qualquer lugar; ancore-a com `^…$`),
ou verifica `exists` / `!exists`. O valor é escrito como está: `200`, `true`,
`null`, `"quoted text"` ou texto simples, nunca uma `{{variable}}`.

`# @capture name = subject` guarda um valor `status`, `header Name`, `body` ou de JSONPath
como `{{name}}`. Uma captura que não encontra nada limpa o nome e avisa nos
avisos.

## Manipuladores de resposta

Um manipulador de resposta JavaScript roda depois que a resposta chega, no seu próprio
[Node.js](https://nodejs.org). Escreva-o depois da requisição, inline ou em um arquivo
ao lado do arquivo `.http`:

```http
### Sign in
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

> {%
  client.test("signed in", () => {
    client.assert(response.status === 200, "status " + response.status);
    client.assert(response.body.token, "no token");
  });
  client.global.set("token", response.body.token);
  client.log("token for", response.body.user.name);
%}

> ./checks/login.js
```

Os manipuladores usam a API da JetBrains:

| Objeto | O que tem |
| --- | --- |
| `client` | `test(name, fn)`, `assert(condition, message)`, `log(…)` (também `console.log`), `exit()`, `global.get/set/clear/clearAll/isEmpty` |
| `response` | `body` (interpretado quando a resposta é JSON, senão texto), `status`, `headers.valueOf(name)` / `valuesOf(name)`, `contentType.mimeType` / `.charset`, `cookies()`, `cookiesByName(name)` |
| `request` | `method`, `url`, `body` e `headers` como enviados (`tryGetSubstituted()`, e `getRaw()` como escritos), `environment.get(name)`, `variables.get(name)` |
| `jsonPath(value, path)` | Um valor de um objeto ou de um texto JSON: `jsonPath(response.body, "$.items[0].id")` |

Um teste cuja função retorna uma promise é aguardado, então `fetch` pode ser usado
com `await`. Um erro para o manipulador e aparece na aba Testes com a
linha dele no arquivo `.http` (ou no arquivo do manipulador); sem teste para contar, o
título da aba diz **Erro do script de tratamento da resposta** e a contagem é um ✗ vermelho.
As linhas de `client.log` também aparecem ali, em **Saída do script** quando são tudo
o que há. `xpath`, respostas transmitidas em fluxo e
`crypto.subtle` ainda não são suportados.

## Scripts pré-requisição

Um script pré-requisição roda antes de a requisição dele ser resolvida e enviada. Escreva-o
acima da linha da requisição, inline ou em um arquivo:

```http
### Signed upload
< {%
  const body = request.body.tryGetSubstituted();
  const signature = crypto.hmac.sha256()
    .withTextSecret(request.environment.get("signingKey"))
    .updateWithText(body)
    .digest().toHex();
  request.variables.set("signature", signature);
  request.variables.set("token", jwt.sign({ sub: "ada" }, request.environment.get("signingKey"), { expiresIn: 300 }));
%}
POST https://api.example.com/upload
X-Signature: {{signature}}
Authorization: Bearer {{token}}
Content-Type: application/json

{ "name": "report", "size": {{size}} }
```

Um script pré-requisição tem `client` (como em um manipulador), `request` (`url`, `headers`
e `body` com `tryGetSubstituted()` para a requisição tal como ela se resolve
antes do script e `getRaw()` como escrita, `method`, `environment.get`,
`variables.get`) e:

| Auxiliar | O que faz |
| --- | --- |
| `request.variables.set(name, value)` | Uma variável só para esta requisição, usada como `{{name}}`. Ela prevalece sobre todas as outras variáveis, incluindo as linhas `@name = value` do arquivo |
| `crypto.sha256()`, `crypto.md5()`, `crypto.sha1()`, `crypto.sha384()`, `crypto.sha512()`, `crypto.sha3("256")` | Um hash: `.updateWithText(text)`, `.updateWithHex(hex)` ou `.updateWithBase64(text)`, depois `.digest().toHex()` ou `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()` (e os outros) | Um HMAC: `.withTextSecret(secret)`, `.withHexSecret(hex)` ou `.withBase64Secret(text)` primeiro, depois como um hash |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | JSON Web Tokens com um segredo (HS256/384/512) ou uma chave PEM (algoritmos RS, PS e ES); as opções incluem `algorithm`, `expiresIn`, `audience`, `issuer`, `subject` |

`crypto` e `jwt` também funcionam nos manipuladores de resposta. Se um script pré-requisição não puder
rodar (uma pasta não confiável, sem Node.js, um erro, um tempo limite), a requisição dele
**não é enviada**, e a visualização da resposta abre em um cartão **O script pré-requisição não foi
executado** que diz por quê (veja [Quando uma requisição falha](/docs/http-client-responses#when-a-request-fails));
as outras requisições de um Executar todas ainda rodam. Um script que parou com um erro
o mostra na aba Testes, em **Erro do script pré-requisição**; o botão
**Mostrar a saída do script** do cartão o abre. `client.exit()` encerra o script e
envia a requisição.

## Depurar scripts

**HTTP: Depurar a requisição no cursor** (`http.debugRequest`) envia a requisição no
cursor com os scripts pré-requisição e os manipuladores de resposta dela sob o
[depurador JavaScript](/docs/javascript-typescript#debugging). Também é **Depurar requisição** no
menu de contexto de um arquivo `.http`, e o que Depurar faz em um arquivo `.http`. Um
script para nos pontos de interrupção dele com a pilha de chamadas, as variáveis, as inspeções e o
passo a passo de qualquer sessão JavaScript. Quando você continua, a requisição segue.

- Defina pontos de interrupção nas linhas de um bloco `{% %}` no próprio arquivo `.http`,
  ou em um arquivo de script `./check.js`. Em outros lugares de um arquivo `.http` não há
  nada em que parar, então nenhum ponto de interrupção é definido ali.
- Precisa da depuração JavaScript, como para um arquivo `.js`:
  [instale o vscode-js-debug](/docs/debugging-adapters#installing-adapters), e mantenha
  **Ativar a depuração (DAP)** ativado em **Configurações → Depuração** (vem ativado por padrão).
- Um script em pausa não é interrompido pelo tempo limite dos scripts. Se o depurador não
  se anexar em 30 segundos, o script é interrompido.
- **Reiniciar** não envia a requisição de novo; execute Depurar requisição de novo.
- O script roda como sempre: só a partir de uma pasta confiável, sem as suas
  variáveis de ambiente, sob o modelo de permissões do Node. O inspetor do Node é
  permitido só para Depurar requisição, em uma porta aleatória nesta máquina. O Node consegue
  deixar um depurador entrar sob o modelo de permissões a partir do Node.js 24.12; em um
  Node mais antigo, um script sendo depurado roda sem o modelo de permissões, e
  o console de depuração, a barra de status e os avisos da resposta avisam disso.

## Variáveis de sessão

O que `client.global.set` ou `@capture` guarda é usado pelas requisições posteriores como
`{{name}}`: pelas próximas requisições de um **Executar todas**, ou quando você as executa uma por
uma, enquanto o arquivo estiver aberto. Tem precedência sobre uma variável de ambiente
com o mesmo nome, e uma linha `@name = value` no arquivo tem
precedência sobre ela. O valor dela é enviado como está: um `{{…}}` dentro dele não é
preenchido. As variáveis de sessão são limpas quando você escolhe outro ambiente ou
fecha o arquivo. Um `{{name}}` que o arquivo define assim (com `@capture`, ou com
`client.global.set` ou `request.variables.set` em um script inline ou em um arquivo de script
que o arquivo executa) não é sublinhado como não resolvido. Depois que você edita um arquivo
de script, os sublinhados se atualizam na próxima vez que o arquivo `.http` é verificado: quando
você o edita ou escolhe outro ambiente.

`client.global.headers.set(name, value)` adiciona um cabeçalho às requisições que
vêm depois, e à própria requisição quando um script pré-requisição o define. O próprio
cabeçalho com esse nome de uma requisição prevalece, um cabeçalho `Host` nunca é definido, e
`client.global.headers.clear(name)` remove um. Os cabeçalhos globais são limpos junto com
as variáveis de sessão.

## O que um manipulador pode fazer

Os manipuladores e os scripts pré-requisição são código que veio com a pasta, então eles
só rodam a partir de uma pasta **confiável**: o Editora pergunta uma vez por execução, com **Cancelar** como
botão padrão, e a resposta é a mesma confiança que os
[segredos](/docs/http-client#secrets-and-trusted-folders) e os scripts de build usam. Em uma pasta em que você
não confia, os manipuladores são ignorados com um aviso enquanto `@assert` e `@capture`
ainda rodam, e uma requisição com um script pré-requisição não é enviada. Um arquivo de script
também precisa estar em uma pasta confiável, e ter no máximo 1 MB.

O Node.js é iniciado sem as suas variáveis de ambiente, então um manipulador não consegue ler um
token de `process.env`. No Node.js 20 ou mais recente ele roda sob o modelo de permissões
do Node: não pode gravar arquivos, iniciar processos nem usar worker threads. Um valor que a
requisição leu de `$processEnv`, `$env` ou `$dotenv` chega mascarado ao manipulador.
Um script **pode** fazer requisições de rede. Ele é interrompido depois de 10 segundos. Os scripts
em um arquivo remoto (SFTP) não rodam.

Os scripts nunca veem segredos: `request.environment.get` retorna os valores de ambiente
como escritos, então `{{$dotenv KEY}}` continua sendo esse texto. Guarde uma chave de assinatura em
`http-client.private.env.json` como um valor simples. Um valor que um script define é enviado
como está, nunca preenchido, então um script não consegue fazer uma requisição ler `$env` ou
`$dotenv`. Quando uma requisição que lê um segredo vai para um host montado a partir do
valor de um script (ou do de uma resposta anterior), a pergunta sobre segredos diz que o host é
escolhido por uma resposta anterior ou por um script.

**Configurações → Web** desativa os scripts, escolhe o Node.js a usar e define o
tempo limite. Deixado vazio, os scripts rodam no mesmo Node.js que Executar: o
`.nvmrc` ou `.node-version` de um projeto, depois a configuração **Node.js**, depois o `node` do
`PATH` (veja [Qual Node.js roda](/docs/javascript-typescript#running)). Uma linha Detectado
em **Node.js para scripts HTTP** diz se esse node está lá (*node: encontrado
(/usr/bin/node)* ou *node: não encontrado*), e as linhas dos scripts ficam acinzentadas enquanto
o cliente HTTP ou os scripts dele estão desativados. O
[Doctor](/docs/doctor) mostra qual Node.js os executa e se o modelo de permissões
está ativado.

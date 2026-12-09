---
title: "XML & pom.xml"
description: "O servidor XML lemminx, as configurações dele, o trabalho sem ele e o servidor de pom.xml que entende Maven."
source: e6ec81625364
---

Os arquivos XML recebem inteligência de código do lemminx, e um `pom.xml` do Maven a recebe do lemminx com a extensão Maven dele.

## Servidor de linguagem

Os arquivos XML usam o **lemminx**, o servidor de linguagem XML da Red Hat. O Editora instala uma
versão fixa dele (veja [Instalar o lemminx](#installing-lemminx)), e um
`pom.xml` em uma pasta confiável recebe o
[servidor que entende Maven](#pomxml-and-the-maven-server) no lugar dele. Se os servidores
de linguagem estiverem desativados (Configurações → LSP), o primeiro arquivo XML que uma janela abre pergunta
se você quer ativá-los, uma vez por janela.

Além de `.xml`, `.xsd`, `.xsl` e das outras extensões habituais, estes dialetos
XML abrem como XML, com realce, dobramento, comentários e o servidor de
linguagem: DTDs e os arquivos de entidades e de módulos deles (`.dtd`, `.ent`, `.mod`),
RELAX NG (`.rng`), XSL-FO (`.fo`), XSpec, Schematron (`.sch`), arquivos MSBuild e
NuGet (`.csproj`, `.vbproj`, `.fsproj`, `.props`, `.targets`, `.nuspec`),
`.resx`, XAML, XLIFF (`.xlf`, `.xliff`), listas de propriedades (`.plist`), XUL, KML,
GPX, bibliotecas de tags JSP (`.tld`), Java Web Start (`.jnlp`), XMI e DITA
(`.dita`, `.ditamap`). Um arquivo cujo nome não indica nenhuma linguagem e que começa com
`<?xml` (um `AndroidManifest`, por exemplo) também é XML; veja
[Quando o nome do arquivo não diz nada](/docs/languages#when-the-file-name-says-nothing).

Cinco dessas extensões também pertencem a outros formatos, então um arquivo `.mod`, `.sch`,
`.props`, `.targets` ou `.fo` só abre como XML quando o texto dele começa com
`<` (depois de linhas em branco ou de uma marca de ordem de bytes). Um módulo Modula-2 ou um esquemático
do KiCad abre como texto simples e nunca chega ao servidor XML. Digitar um `<` no
início de um arquivo assim o torna XML de novo; uma linguagem que você mesmo escolheu ou um
shebang é mantido.

Os arquivos XML do projeto compartilham um servidor, e todo arquivo XML fora do
projeto compartilha **mais um por janela**, seja qual for a pasta ou o módulo Maven em que
esteja, em vez de um servidor por pasta; a linha de status chama a pasta desse servidor de
*arquivos fora do projeto*. Um arquivo XML mantém o servidor ativo até
**100.000 linhas**, mesmo acima do limite **Desativar o servidor de linguagem acima de**
(50.000 linhas por padrão); a partir de 200.000 linhas (ou 16 MB) todo arquivo abre
no modo de arquivo grande, sem o servidor de linguagem dele (veja
[Desempenho](/docs/troubleshooting#performance)).

### O que o servidor XML acrescenta

- **Validação** contra a gramática XSD, DTD ou RELAX NG do arquivo. Um arquivo que
  não indica nenhuma gramática não recebe o problema "No grammar constraints"; veja
  [Arquivos sem gramática](#xml-settings).
- **Autocompletar** dos elementos, atributos e valores de enumeração do esquema.
  Eles vêm primeiro depois de `<` e dentro de um elemento; *Insert Comment* e *Insert
  CDATA* aparecem por último.
- **Ir para a definição** e Ctrl/Cmd-clique em um `schemaLocation`, no system id de um DOCTYPE
  ou no href de um `xml-model` abre esse esquema ou DTD, e no `href`
  de um `xsl:include` ou `xsl:import` (ou de um `xi:include` do XInclude) abre
  esse arquivo, resolvido a partir da pasta do documento. Um href com codificação percentual
  (`sub%20dir/lib.xsl`), um URI `file:` e um XInclude no namespace padrão
  também funcionam, assim como `file://localhost/…` e um href com uma `?query`. Em um
  `schemaLocation` dentro de um XSD (`xs:include`, `xs:import`), abre o
  esquema incluído. Quando o arquivo que um link indica não existe (um include, um schema
  location, um DOCTYPE), a linha de status diz *lib.xsl não existe*. Em um
  elemento ou atributo ligado a um XSD, vai para a declaração no XSD.
  Um `pom.xml` no servidor Maven recebe o mesmo: F12 no schema location dele ou
  em um elemento que a extensão Maven não trata vai para o esquema do POM.
- **Mostrar documentação** e **Mostrar o problema no cursor** mostram o problema inteiro
  no cursor acima de qualquer documentação, incluindo a lista do lemminx com os
  elementos ou valores permitidos ali.
- **Formatar documento** formata pelo servidor, com os padrões XML do VS Code
  sob as [configurações abaixo](#xml-settings): até duas
  linhas em branco seguidas são mantidas, uma tag de abertura escrita em várias linhas (o
  cabeçalho `<project>` de um pom, por exemplo) mantém as quebras de linha, com as linhas de
  continuação recuadas em dois, e comentários e CDATA ficam como foram escritos. Sequências de
  espaços e quebras de linha dentro do texto de um elemento são juntadas, a menos que o
  elemento esteja em **Manter o texto como está em** ou tenha
  `xml:space="preserve"`.
- **Tab** recua de novo a linha atual do jeito que o servidor a formataria,
  também com o cursor dentro da tag de abertura de um elemento. Quando o servidor não dá
  resposta, Tab recua como faz sem servidor.
- **Correções rápidas.** Em um arquivo sem gramática, as correções *Generate … and
  bind* do lemminx (XSD, DTD ou RelaxNG) escrevem o arquivo da gramática ao lado do documento
  e ligam o documento a ele com `xsi:noNamespaceSchemaLocation`, um DOCTYPE
  ou `xml-model`. Essas correções só são oferecidas enquanto
  [Arquivos sem gramática](#xml-settings) reporta alguma coisa; **XML: Gerar
  gramática…** as oferece seja qual for o valor. *Bind to existing
  grammar/schema* faz o que **XML: Vincular a uma gramática…** faz. Uma correção que não pode ser
  aplicada fecha qualquer aba que tenha aberto. As gramáticas e correções geradas são recuadas
  como o arquivo, do jeito que ele está recuado agora, e não como estava ao ser aberto.
  *Minify XML* não é oferecido como correção de um problema; fica em Gerar,
  e em Ações de código em uma linha sem problema.
- **Renomear** diz que não pode renomear onde o servidor recusa, em vez de
  abrir um diálogo que não faz nada.
- **Lentes de código** nas declarações de XSD e DTD contam as referências delas, quando
  as lentes de código estão ativadas. Elas são pedidas de novo quando o servidor diz que mudaram,
  por exemplo depois que você altera os catálogos XML.

Quatro comandos da paleta acompanham o servidor:

| Comando | O que faz |
| --- | --- |
| **XML: Revalidar arquivo** | Valida o arquivo de novo, depois que o esquema ou a DTD dele mudou no disco. Também funciona em um `pom.xml` no servidor Maven. |
| **XML: Revalidar todos os arquivos abertos** | Esquece as gramáticas em cache e valida de novo todos os arquivos XML abertos. |
| **XML: Vincular a uma gramática…** | Escolhe um arquivo XSD, DTD ou RELAX NG e depois liga o documento a ele com um schema location (`xsi:noNamespaceSchemaLocation` ou `xsi:schemaLocation`), um DOCTYPE ou uma instrução `<?xml-model?>`. Só arquivos locais. Um `xml-model` do Schematron contém regras, não uma gramática, por isso não conta como ligação. |
| **XML: Gerar gramática…** | Pede ao servidor uma gramática feita a partir do arquivo (um XSD, uma DTD ou RELAX NG, ligada por um schema location, um DOCTYPE ou `xml-model`), deixa você escolher uma, e então a escreve ao lado do arquivo e liga o arquivo a ela. Só arquivos locais com um elemento raiz. Um XSD pode ser gerado em qualquer pasta, confiável ou não: o Editora traz o esquema do W3C de que o lemminx precisa para isso. Um arquivo que já tem um DOCTYPE não recebe a oferta de um segundo. |

Os dois comandos de ligação deixam em paz um arquivo que já está ligado: a linha de
status diz a que ele está ligado e por meio de quê (um DOCTYPE externo, um
`xml-model` ou um schema location na raiz); remova essa ligação primeiro.
Um DOCTYPE que contém só um subconjunto interno não é uma ligação; uma DTD é então
ligada com `xml-model` em vez de um segundo DOCTYPE. Para um documento cujo elemento
raiz está em um namespace, as duas opções de XSD ficam de fora: o esquema que o lemminx
gera não tem namespace e reprovaria o documento de imediato.

Um arquivo de esquema, DTD ou RELAX NG alterado fora do Editora (editado em outro lugar,
gerado de novo por um build, ou alterado por um pull ou checkout) revalida os arquivos
XML abertos que o usam, também quando a pasta dele está recolhida na árvore do Projeto,
quando o próprio esquema está aberto em uma aba em segundo plano, e depois que você o recarrega.

![config.xml com uma tag de fechamento digitada errada na linha 11 e a janela Problemas listando o erro do servidor XML: The element type author must be terminated by the matching end-tag </author> (ETagRequired); a barra de status mostra LSP: lemminx](/screenshots/docs/xml-problems.png "Um erro de boa formação do lemminx, no editor e em Problemas.")

### Configurações de XML

O cartão **XML** em **Configurações → LSP** reúne as configurações do servidor, sob
três títulos: **Validação**, **Formatação (servidor XML)** e **Estrutura**.
Uma pesquisa nas configurações que encontra uma linha mostra também o título dela. O Editora as envia
quando o servidor inicia (o servidor do `pom.xml` do Maven também as recebe), e uma
alteração chega ao servidor em execução sem reiniciar.

| Configuração | Opções | Padrão |
| --- | --- | --- |
| **Baixar esquemas** | Nunca · Só em pastas confiáveis · Sempre | Só em pastas confiáveis |
| **Arquivos sem gramática** | Nada · Dica · Aviso | Nada |
| **Catálogos XML** | arquivos de catálogo OASIS, separados por ponto e vírgula | nenhum |
| **Associações de esquemas** | entradas `pattern=schema`, separadas por ponto e vírgula | nenhuma |
| **Quebrar texto longo ao formatar** | ativado · desativado | desativado |
| **Manter o texto como está em** | nomes de elementos, separados por ponto e vírgula | `xsl:text`, `xsl:comment`, `xsl:processing-instruction`, `literallayout`, `programlisting`, `screen`, `synopsis`, `pre`, `xd:pre` |
| **Atributos ao formatar** | Manter como estão · Um por linha · Um por linha, alinhados ao primeiro | Manter como estão |
| **Elementos vazios ao formatar** | Manter como estão · Recolher para `<a/>` · Expandir para `<a></a>` | Manter como estão |
| **Espaço antes de />** | ativado (`<a />`) · desativado (`<a/>`) | ativado |
| **Limite de elementos da Estrutura** | um número | 5.000 |

- **Baixar esquemas** decide se o lemminx pode buscar na internet os XSDs, DTDs e
  gramáticas RELAX NG que um arquivo indica (`xsi:schemaLocation`, DOCTYPE, `xml-model`),
  inclusive por http simples. Com *Só em pastas confiáveis*, um
  arquivo em uma [pasta confiável](/docs/trusted-folders) recebe os
  esquemas dele, e confiar em uma pasta ativa os downloads para ela. Arquivos fora do
  projeto aberto nunca estão em uma pasta confiável. Quando um esquema não foi baixado
  porque a pasta do arquivo não é confiável, o arquivo avisa isso com um
  botão **Confiar na pasta**, e a linha de status cita **Espaço de trabalho: confiar nesta
  pasta** e esta configuração. Confiar ativa o download sem reiniciar.
  A linha de status cita só o que ajudaria: a configuração quando ela está em *Nunca*,
  e abrir a pasta como projeto, para um arquivo fora dele.
  Entidades externas nunca são resolvidas.
- **Arquivos sem gramática**: uma dica aparece na janela Problemas assim
  como um aviso.
- **Catálogos XML** mapeiam endereços de esquemas e DTDs para cópias locais, para que funcionem
  sem downloads. Um caminho relativo é procurado na pasta raiz de cada
  projeto.
- **Associações de esquemas** ligam arquivos a uma gramática pelo nome, por exemplo
  `*.myconf.xml=schemas/myconf.xsd`. Um padrão sem pasta corresponde ao nome do
  arquivo em qualquer pasta, e um caminho de esquema relativo fica sob a pasta raiz do
  projeto. Assim, um caminho relativo só vale para arquivos do projeto aberto;
  os arquivos fora dele recebem as associações cujo esquema é um caminho absoluto ou uma
  URL. O mesmo vale para um caminho de catálogo relativo.
- **Quebrar texto longo** quebra o texto e as tags longas na coluna de preenchimento do editor
  (a coluna em que Preencher parágrafo quebra). Desativado, nada é quebrado, mas sequências de
  espaços e quebras de linha no texto de um elemento continuam sendo juntadas. O recuo
  segue sempre o do próprio arquivo.
- **Manter o texto como está em** indica os elementos cujo texto o servidor nunca
  reorganiza: por padrão o `xsl:text` do XSLT e os seus irmãos, e os elementos literais do DocBook e do HTML,
  como `pre` e `programlisting`. Um elemento com
  `xml:space="preserve"` é sempre mantido como foi escrito. Uma lista vazia reorganiza
  o texto de todos os elementos.
- As configurações **Atributos**, **Elementos vazios** e **Espaço antes de />**,
  como Quebrar, só se aplicam pelo servidor.
- **Limite de elementos da Estrutura** limita quantos elementos a Estrutura e o dobramento listam
  para um arquivo, com ou sem o servidor. Quando um arquivo o atinge, a linha
  de status cita esta configuração. Reabra o arquivo para que um novo limite se aplique.

Os esquemas que o lemminx baixa ficam em `cache/lemminx` na pasta de
configuração do Editora, não em `~/.lemminx`, e a exportação das configurações os deixa de fora.
A linha **Cache de esquemas XML** do [Doctor](/docs/doctor) mostra o
tamanho e a pasta deles, com **Limpar**.

### Sem o servidor XML

- **Formatar documento** continua funcionando em XML: um formatador embutido põe um elemento
  por linha, com o recuo do próprio arquivo. Texto, CDATA e conteúdo
  `xml:space="preserve"` são mantidos exatamente como foram escritos, até duas linhas
  em branco seguidas são mantidas, um comentário na linha do que ele segue continua
  ali, e o cursor fica no caractere em que estava. Um arquivo cujas tags não
  se aninham fica como está, com uma mensagem de "não está bem formado". A formatação roda em
  segundo plano, então um arquivo grande não congela a janela. Se você trocar de aba
  enquanto isso, o resultado ainda vai para aquele arquivo e a linha de status o
  cita; se você editar o arquivo enquanto isso, nada é alterado e a linha de status
  diz para executar de novo. Formatar documento no mesmo arquivo enquanto ele é formatado
  avisa isso; outra aba pode ser formatada ao mesmo tempo. No modo de arquivo grande, pergunta antes
  (*Formatar big.xml?*) uma formatação que mais do que dobraria o número de
  linhas. Este formatador ignora as configurações de formatação acima,
  que só se aplicam pelo lemminx.
- **Estrutura** lista todos os elementos, folhas incluídas, pelo nome qualificado
  e pelo atributo `name`, `id`, `match` ou `ref`, por exemplo
  `xs:element name="note"` ou `xsl:template match="/"`. Com o servidor, o
  esboço mostra só o documento, sem as linhas *Grammars* do lemminx.
- **Uma DTD** (`.dtd`, `.ent`, `.mod`) lista as suas declarações na Estrutura: cada
  elemento com os seus atributos, depois as entidades (`&name;` e `%name;`) e as
  notações. Comentários e seções `IGNORE` são ignorados. Com o servidor, usa-se o
  esboço do próprio lemminx. Uma DTD não tem visualização em árvore XML.
- **Fecho automático de etiquetas HTML/XML**: digitar por hábito a tag de fechamento depois da que
  o Editora inseriu (`x</from>`) passa por cima dela em vez de escrever uma segunda,
  mas só quando é a tag de fechamento do elemento que você está fechando. Digitar
  `</b>` dentro de `<p>Hello <b>world|</p>` escreve `</b>` antes do `</p>`, e um
  erro de digitação como `</itme>` vira uma tag própria em vez de renomear a tag de fechamento
  depois dele. Enquanto passa por cima da tag de fechamento, toda tecla age sobre o que você
  digitou, não sobre a tag de fechamento: Backspace, Ctrl/Shift/Alt+Backspace, Delete,
  Enter, Tab, uma colagem e os comandos de corte do Emacs. Um espaço antes de `>` não atrapalha, e
  mover o cursor encerra a passagem por cima. O mesmo vale em HTML, onde os nomes das tags
  correspondem sem diferenciar maiúsculas de minúsculas. Com a renomeação automática ativada, os cortes de palavra do Emacs (M-DEL, M-d) em
  um nome de tag mantêm o cursor nessa tag, então digitar de novo o nome de uma tag de fechamento
  renomeia o elemento dela.

### Instalar o lemminx

**Instalar…** no cartão XML, o banner em um arquivo XML ou **Instalar: servidor de
linguagem…** instala o **lemminx 0.31.2**, o build nativo da versão 0.29.3 do
vscode-xml da Red Hat no GitHub (cerca de 17 MB). Tanto o download quanto o
programa dentro dele são verificados contra o SHA-256 que a versão publica. O
servidor instalado recebe uma requisição antes de ser mantido. As Configurações e o
[Doctor](/docs/doctor) mostram qual lemminx está rodando, e o Doctor
oferece **Atualizar…** quando um Editora mais novo passa para uma versão mais recente.

A instalação deixa em branco o comando XML nas Configurações, e um comando em branco executa
a cópia do próprio Editora antes de qualquer coisa no seu `PATH`. **Redefinir para o valor padrão**, ou
configurações importadas de outro computador, portanto o mantêm conectado.

O banner não é oferecido enquanto o servidor XML está desligado. Quando o comando
XML que você definiu aponta para um programa que não existe, ele abre as Configurações em vez de
instalar por cima.

O build nativo do lemminx precisa da **glibc 2.34** ou mais recente no Linux. Em um sistema
mais antigo, Instalar avisa isso e não instala nada; se o
[servidor do `pom.xml` do Maven](#pomxml-and-the-maven-server) estiver
instalado, os arquivos XML usam o lemminx em Java dele, mostrado como *lemminx em Java
0.30.1 (alternativa)* nas Configurações e no Doctor. Essa alternativa é XML simples: nunca
carrega a extensão Maven, então um pom em uma pasta não confiável fica só com o esquema,
e ela também valida e completa RELAX NG. O Editora remove os arquivos de assinatura
dos jars do servidor ao instalá-los (e corrige uma instalação anterior
na próxima vez que inicia), o que o suporte a RELAX NG exige. Um comando XML
seu que carregaria o lemminx-maven não é iniciado: a barra de status
diz por quê, Configurações → LSP o mostra como problema e o Doctor como erro.
Atualizar o servidor Maven também para o XML enquanto o XML roda no lemminx em Java dele. Um servidor que sai assim
que inicia mostra a própria mensagem de erro na linha de status, nas Configurações e no
Doctor, em vez de *encontrado* e *OK*.

### pom.xml e o servidor Maven

Um `pom.xml` recebe o **servidor que entende Maven**: o lemminx da JVM mais a
extensão lemminx-maven, mostrado como **lemminx-maven** nas Configurações, no Doctor e na
barra de status. Ele acrescenta o autocompletar de dependências, plugins e GAV, o autocompletar de
`<scope>`, `<packaging>`, fases, goals e parâmetros de `<configuration>`
de plugins, hover com a versão gerenciada de uma dependência e onde ela é gerenciada,
Ir para a definição em parents, propriedades, módulos e plugins, as verificações do próprio Maven
(um artefato que não pode ser resolvido, uma versão gerenciada ausente ou duplicada,
um módulo ausente) e refatorações como *Extract as new property*.
Todos os outros arquivos XML continuam com o lemminx nativo e rápido, e as
[configurações de XML](#xml-settings) valem para os dois.

Ele roda no **JDK padrão** escolhido em Configurações → Ferramentas de compilação (senão, no `java` do seu `PATH`), tanto para Instalar… quanto para o
próprio servidor. A raiz dele é o pom mais externo de uma cadeia contínua, então um
reactor de vários módulos é servido por uma única JVM: no projeto aberto, aberto sem
projeto, e para um projeto Maven ao lado do aberto. A barra de status diz
*carregado e pronto* só depois que o servidor reporta que terminou a própria inicialização
do Maven, já que ele responde ao handshake muito antes de poder responder a uma requisição. Os
diagnósticos dele levam o nome do servidor, o aviso "resource is downloading" do esquema
é mostrado como informação em vez de erro, e os itens de propriedade `${…}`
ficam fora do autocompletar de artefatos a menos que você tenha digitado `$`.

**Confiança na pasta.** Para montar o modelo Maven de um pom, o lemminx-maven busca os
parents, BOMs, plugins e extensões que o pom indica, nos repositórios que o
pom indica, e carrega código de plugins na JVM dele. Por isso ele só serve um pom em uma
[pasta confiável](/docs/trusted-folders): a pasta em que ele rodaria
(o topo do reactor) precisa ser confiável. Qualquer outro `pom.xml` é editado com o
servidor XML simples, que o valida e completa contra o esquema do POM
embutido, e a aba dele diz *A edição com Maven fica desligada até você confiar nesta pasta*
com **Confiar na pasta** e **Agora não**. **Confiar na pasta**, ou
**Espaço de trabalho: confiar nesta pasta** na paleta, pergunta antes (Cancelar é o
padrão) e então confia no projeto aberto quando o arquivo está nele, senão no
reactor do próprio pom. Para qualquer outro arquivo fora do projeto não confia em nada:
abra primeiro a pasta desse arquivo como projeto. Em todas as janelas, os poms abertos
da pasta, abas em segundo plano incluídas, passam então de imediato para o servidor Maven. Revogar
essa confiança (Configurações → Avançado → Pastas confiáveis) para o servidor Maven
na pasta e devolve os poms dela ao servidor XML, com os seus diagnósticos.
Enquanto o servidor Maven não estiver instalado, um pom em uma pasta não confiável oferece
instalá-lo, dizendo que ele só roda em pastas em que você confia.

**Esquemas do POM embutidos.** O Editora traz os esquemas do POM 4.0.0 e 4.1.0 do Maven
e entrega aos dois servidores XML desta máquina um catálogo para eles, antes dos seus
próprios catálogos. Um pom que indica `maven-4.0.0.xsd` (por http ou https, ou o antigo
`maven-v4_0_0.xsd`) é, portanto, validado e completado com os downloads de esquemas
desativados, em uma pasta não confiável ou fora de qualquer projeto. As cópias ficam em `cache/schemas` na
pasta de configuração do Editora; o **Limpar** do Doctor no cache de esquemas XML as preserva.

O **autocompletar** lista os artefatos do seu repositório local (`~/.m2`). **Pesquisar
no Maven Central ao completar coordenadas do pom.xml**, no cartão do servidor em
Configurações → LSP e desativado por padrão, também consulta o search.maven.org enquanto você digita, então
o que você digita é enviado a ele; nada é baixado de antemão. Alterar a
configuração reinicia o servidor. O Editora informa ao servidor qual repositório local
usar, expandindo `${env.…}` e as propriedades do sistema em `<localRepository>` como
o Maven faz. O lemminx-maven guarda o que resolve em `.lemminx-maven` ao lado
desse repositório: `~/.m2/.lemminx-maven` por padrão, ou ao lado da pasta que
`<localRepository>` indica em `~/.m2/settings.xml`. Os autocompletares de propriedades `${env.*}`
listam os nomes das variáveis, mas nunca mostram os valores delas. O [Doctor](/docs/doctor) o lista como
**Armazenamento de artefatos do lemminx-maven**, com **Limpar**.

**Instalação.** Enquanto o servidor Maven não estiver instalado, um `pom.xml` em uma
pasta confiável o oferece em um banner que diz o que ele acrescenta, com **Instalar**
e **Agora não**. Instalar baixa o lemminx-maven 0.12.0 e as três bibliotecas
que o pacote dele deixa de fora (Guava, Commons Lang e jsoup), cerca de 16 MB no total, do
repositório Eclipse e do Maven Central, cada uma fixada por versão e checksum,
em uma única pasta. Depois, inicia o servidor e lhe faz uma requisição de hover antes
de manter a instalação. Um servidor que não consegue responder é recusado com o motivo,
e a instalação anterior continua no lugar. Quando o comando que você definiu para o
servidor aponta para um programa que não existe, o banner oferece **Configurações…**
no lugar. A instalação deixa em branco o comando nas Configurações, e um comando em branco
executa a cópia do próprio Editora, então **Redefinir para o valor padrão** o mantém.

Uma pasta à qual falta algum dos jars, ou cujo jsoup não é uma versão 1.14,
não conta como instalada: o `pom.xml` volta para o servidor XML, o cartão em Configurações →
LSP mostra *lemminx-maven: incompleto — Instalar… o repara*, e o
[Doctor](/docs/doctor) cita os jars que faltam ao lado de um
botão **Instalar…**. Clique nele uma vez para reparar a pasta. Instalar põe o jsoup
1.14.3, a linha de que o renderizador de documentação do servidor precisa; com um jsoup mais novo,
todo hover em um elemento documentado pelo esquema falha.

**Enquanto você edita um pom:**

- A **Estrutura** nomeia uma `dependency`, `plugin`, `exclusion` ou `extension` pelo
  seu `groupId:artifactId`, e um `profile`, `execution`, `repository` ou
  `pluginRepository` pelo seu `id`, tanto no servidor Maven quanto no servidor XML.
- O **hover** em um plugin ou dependência tem um link para o pom em que ele é gerenciado;
  seguir o link abre esse pom na linha que o gerencia. Qualquer link `file:`
  que termina em `#L28` ou `#L28,22` abre o arquivo nessa linha e coluna, a menos que
  um título Markdown responda pelo mesmo nome.
- ***Extract as new property in parent*** funciona com o pom pai aberto ou
  fechado. Se o pai tiver alterações não salvas, ou tiver mudado no disco desde a
  requisição, a edição é recusada com um motivo; salve-o e tente de novo.
- Um **pom malformado** (um que não é XML bem formado no disco) pararia o
  autocompletar de dependências do lemminx-maven em todo lugar, oferecendo só *Insert
  Comment* e *Insert CDATA*. O Editora tira esse pom do espaço de trabalho do servidor
  Maven, para que o autocompletar de groupId, artifactId e version
  continue funcionando, e a barra de status o cita: *broken/pom.xml deixado de fora (XML
  mal formado, linha 11)…*. Ele olha os arquivos que o servidor Maven lê:
  `pom*.xml`, `*pom.xml` e `*.pom` até dez pastas de profundidade, `node_modules` e
  `build` incluídas, mas não pastas ocultas nem `target`. O Editora só age quando
  o próprio servidor Maven reporta a falha, então uma resposta vazia legítima
  não muda nada.
- O lemminx-maven também falha em alguns poms que são XML bem formado: uma tag repetida
  ou escrita errada, ou um DOCTYPE que declara entidades, sob um parent que ele
  não consegue resolver offline. Então a barra de status diz uma vez que o autocompletar do Maven
  está desligado e cita o pom e a linha prováveis, por exemplo *…provavelmente
  dup/pom.xml (`<dependencies>` aparece duas vezes, linha 13)*; o Registro da aplicação tem
  a mensagem do próprio servidor.
- Quando esse pom é corrigido (salvo no Editora, ou corrigido por um checkout ou outro
  editor, em qualquer pasta), o Editora reinicia o servidor Maven só desse projeto,
  e os poms abertos dele passam de imediato para o novo servidor. O servidor Maven
  de cada projeto reporta *carregado e pronto* por conta própria.
- **XML: Revalidar arquivo** valida o pom de novo.

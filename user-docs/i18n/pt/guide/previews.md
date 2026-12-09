---
title: Visualizações inteligentes de arquivos
description: "Visualizações renderizadas e em linguagem simples de arquivos de dados e de configuração, de árvores JSON, YAML e TOML e documentação OpenAPI a arquivos systemd, ssh e crontab."
source: 67fdd1b02919
---

Muitos tipos de arquivo ganham a mesma visualização de 3 modos (Editor /
Dividido / Visualização) que o Markdown, transformando dados e configurações
brutos em algo legível. Todas vêm **ativadas por padrão**, e cada tipo de
visualização tem sua própria opção no cartão **Pré-visualizações de ficheiros**
de **Configurações → Editor**.

Qualquer que seja o arquivo, os mesmos dois comandos alternam a exibição: **`view.togglePreview`**
alterna entre o editor e a visualização completa, e **`view.toggleSplitPreview`**
alterna entre o editor e um editor dividido com a visualização ao lado. Eles
agem sobre o tipo de visualização do arquivo ativo, então não há nada por tipo
para decorar. Um controle flutuante de 3 modos também aparece no canto superior
direito de todo arquivo que tem visualização.

## Dados estruturados e documentação de API

- `.json`, `.yaml` e `.toml` renderizam uma **árvore de dados** recolhível e colorida por tipo.
- JSON Lines (`.jsonl`, `.ndjson`, `.jsonlines`) renderiza seus registros como uma árvore
  indexada pelo número da linha; uma linha que não é um único valor JSON mostra
  um link para ela em vez disso.
- `.xml` (xsd, xsl, fxml, wsdl, rss e assim por diante) renderiza uma **árvore
  DOM** fiel de tags, atributos e texto. Um `pom.xml` ganha
  [uma renderização própria](#maven-poms) em vez disso. Quando um arquivo XML não
  pode ser renderizado, a visualização mostra a mensagem do parser com um link
  **Linha N, coluna M** que leva ao ponto (uma exibição só de visualização
  passa para Dividido para mostrá-lo). Um DTD
  (`.dtd`, `.ent`, `.mod`) não é um documento, então não tem visualização; a
  Estrutura dele lista as declarações em vez disso (veja
  [Sem o servidor XML](/docs/xml#without-the-xml-server)).
- Um arquivo JSON ou YAML reconhecido como especificação **OpenAPI 3 / Swagger
  2** é renderizado, em vez disso, como **documentação de API** navegável:
  endpoints com selos coloridos por método, parâmetros, respostas e esquemas.
  Alterne entre a árvore e a documentação com
  `structured.toggleView`.

![petstore.yaml no modo Dividido: o YAML à esquerda e, à direita, a documentação de API intitulada Pet Store 1.0.0 com o servidor e os cartões dos endpoints GET e POST listando parâmetros e respostas](/screenshots/docs/openapi-preview.png "Uma especificação OpenAPI é visualizada como documentação de API ao lado do código-fonte.")

## Poms do Maven

Um `pom.xml` é visualizado como um **resumo**, e não como a árvore XML
genérica, que espalha cada dependência por quatro linhas aninhadas. Você vê as
coordenadas, o parent, a URL e o SCM, depois os módulos, as dependências, as
dependências gerenciadas, os plugins, os plugins gerenciados, os plugins de
relatório, os repositórios, as propriedades e o conjunto próprio de cada
perfil. O nome do artefato e sua versão ficam em colunas alinhadas, para que as
versões possam ser lidas descendo uma coluna, e um nome nunca é quebrado no
meio de uma palavra em uma divisão estreita. Uma linha de repositório leva a
marca *repositório de plugins* quando for um, e *não é o Maven Central* quando a
URL dele estiver em outro lugar. A linha de um perfil diz quando o Maven o
ativa (*ativa quando: jdk [17,), property env.CI*) ao lado da marca
*ativo por padrão*.

O resumo resolve as indireções que de outra forma fariam você subir pelo
arquivo:

- Uma **versão `${property}` é resolvida**, com a referência mantida ao lado
  (`5.10.2  ${junit.version}`), incluindo propriedades definidas em termos de outras
  propriedades e as embutidas `project.*`.
- Uma **versão em branco é preenchida** a partir do próprio `<dependencyManagement>`
  ou `<pluginManagement>` do arquivo e marcada como *gerenciada* (`2.0.17  managed`).
- Para um arquivo local, a **cadeia de parents ao lado** também é lida, por meio de
  `<relativePath>` (o `../pom.xml` padrão do Maven) ou, quando isso falha, o pom
  do parent no seu repositório local, e o mesmo vale para os **BOMs** que o
  arquivo importa, procurados no repositório local. Uma versão que eles
  gerenciam mostra o número com a origem: *de reactor-parent 2.0.0*, *de
  junit-bom 5.11.0 (import)*. A linha do parent cita os arquivos que leu.

Onde os arquivos não têm a resposta, o resumo diz isso: uma versão em branco
sob um `<parent>` declarado que não foi encontrado aparece como *herdada*, um `${…}`
solto aparece como *não resolvido*, e uma versão que um BOM provavelmente
gerencia, mas que o resumo não consegue fixar, aparece como *provavelmente de*
esse BOM. Um arquivo remoto (SFTP) mantém a leitura de um arquivo só. O resumo
ainda não é um pom efetivo: perfis, BOMs importados por um parent e
reescritas de `<relativePath>` via configurações não são seguidos.

O resumo é um lugar para trabalhar, não só para ler. Uma linha leva você ao
elemento correspondente no editor, o título de uma seção recolhe as linhas dela
(**Propriedades** começa recolhida em um pom com mais de doze), e um campo
**Filtrar linhas…** no topo reduz cada seção às linhas que mencionam o texto.
Um pom que não pode ser analisado indica a linha e a coluna do erro, e a
mensagem é um link para ele.

Qualquer arquivo chamado `pom.xml` ou `*.pom` se qualifica, além de qualquer
coisa que pareça um pom, então um `pom-template.xml` ou um `effective-pom.xml` ganha a mesma exibição.
**`pom.toggleView`**, ou **Mostrar como árvore XML** no menu do botão direito
da visualização, alterna para a renderização XML padrão e volta. Configurações
→ Editor → Pré-visualizações de ficheiros desativa o resumo por completo.

Os poms também têm um [submenu Maven](/docs/maven#the-maven-submenu) no menu
do botão direito.

![Um pom.xml no modo Visualização: o nome do artefato shelf-debug-demo e suas coordenadas, depois Dependências com junit-jupiter 5.13.4 no escopo test, Plugins com as versões em uma coluna e Propriedades com seus valores, sob um filtro de linhas](/screenshots/docs/pom-preview.png "A visualização de resumo de um pom.xml: as versões são lidas descendo uma coluna.")

## Arquivos de configuração, decodificados em linguagem simples

![deploy.crontab no modo Dividido: cada agendamento decodificado à direita, como Every 15 minutes e At 02:30, Monday through Friday, com os próximos horários de execução, e uma linha ruim sinalizada com minute 99 out of range](/screenshots/docs/crontab-preview.png "Um crontab decodificado: cada agendamento em linguagem simples com as próximas execuções, e uma linha malformada sinalizada.")

- **crontab** (`crontab`, `*.cron`, `cron.d/*`): cada agendamento em linguagem simples
  (`30 2 * * 1-5` vira "At 02:30, Monday through Friday"), os próximos horários de disparo
  e as macros `@reboot` / `@daily`. Linhas malformadas são sinalizadas com o erro
  do campo.
- **fstab**: cada linha de montagem decodificada, a especificação do dispositivo
  (UUID / LABEL / caminho / CIFS / NFS), o ponto de montagem, o sistema de
  arquivos e as opções.
- Unidades do **systemd** (`.service` / `.timer` / `.socket` / …): cada diretiva
  explicada, com o `OnCalendar=` de um `.timer` decodificado em inglês, mais os próximos
  disparos.
- **Configuração do SSH**: um resumo da conexão em uma linha para cada bloco `Host`, mais
  a explicação das opções.
- **Dockerfile**: um resumo por estágio de build (imagem base, portas, diretório
  de trabalho, usuário, entrypoint, health check).
- Workflows do **GitHub Actions** (detectados pelo conteúdo): um resumo em
  linguagem simples dos gatilhos (com os crons de `schedule:` decodificados) e do runner e dos passos de cada job.

## Linhas do tempo Markwhen

Um arquivo [Markwhen](https://markwhen.com) (`.mw` ou `.markwhen`) é visualizado
como uma **linha do tempo**. Cada linha é um evento: uma data ou um intervalo,
dois-pontos e depois o texto, como em `2026-02 / 2026-04: Design and prototype #Work`. Um título `#`
inicia um grupo, uma linha `#Tag: color` no cabeçalho colore os eventos com essa
etiqueta, e `title:` dá nome à linha do tempo. Uma linha que a visualização não
consegue ler é ignorada, então um arquivo digitado pela metade ainda mostra o
resto.

- **Alternar visão linha do tempo / calendário** (`markwhen.toggleView`, também
  no menu do botão direito da visualização) passa para um **calendário** mensal.
  O Editora lembra a exibição de cada arquivo. Eventos que duram mais de dez
  anos são largos demais para o calendário, que então pede para usar a linha do
  tempo.
- **Exportar linha do tempo para JSON…** (`markwhen.exportJson`, também no menu
  do botão direito) salva a linha do tempo analisada: o título, as cores das
  etiquetas, os grupos e o rótulo, as etiquetas, a linha e as datas de cada
  evento.
- O [modelo de arquivo](/docs/snippets-templates#file-templates) **Markwhen Timeline**
  começa um ano com grupos, intervalos e etiquetas coloridas.

## Notebooks Jupyter

Um notebook Jupyter (`.ipynb`) abre como o seu texto JSON. A visualização mostra
o notebook como o Jupyter mostra, no lugar da árvore JSON:

- **Células Markdown** são renderizadas como Markdown, com as imagens anexadas à
  célula.
- **Células de código** são realçadas na linguagem do notebook sob o seu
  `In [n]:`. `In [ ]:` marca uma célula que nunca foi executada.
- **Saídas** vêm depois da sua célula:
  - texto impresso, e o que foi para o `stderr`;
  - cada valor na sua forma de texto, que é como uma tabela do pandas aparece; o
    valor da própria célula (a última expressão) vem sob `Out [n]:`, como no
    Jupyter;
  - imagens (PNG, JPEG, GIF e SVG);
  - o traceback de um erro, sem os códigos de cor.

Nada em um notebook é executado. Uma saída que é só HTML mostra o texto dela, e
um widget interativo é nomeado em vez de desenhado. A visualização é somente
leitura: edite o JSON no editor, ou o notebook no Jupyter, e a visualização
acompanha. As linhas dela não são as do JSON, então ela não rola junto com o
editor, e um clique duplo não leva ao código-fonte. Ela imprime e exporta para
PDF como um arquivo Markdown.

Um notebook no nbformat 3 ou anterior, ou um que não seja JSON válido, mostra
por que não pode ser lido. Desative a visualização com **Pré-visualização de
notebooks Jupyter (células e saídas)** no cartão **Pré-visualizações de
ficheiros**; o notebook passa então a ter a árvore JSON.

## Visualizadores

- Arquivos `.pdf` abrem em um **visualizador de páginas** somente leitura (rasterizado via PDFBox). A
  barra superior vira as páginas e aplica zoom: −, +, **Ajustar** e **1:1**. A
  roda do mouse aplica zoom em torno do ponteiro, Ctrl/Cmd+roda do mouse aplica
  zoom mais rápido, e o gesto de pinça no touchpad também; Shift+roda do mouse
  desloca na horizontal, Alt+roda do mouse desloca para baixo, um deslize lateral
  desloca, e arrastar desloca, como no [Mapa do projeto](/docs/project-map#panning-and-zooming).
- Imagens (`.png`, `.jpg`, `.gif` e `.bmp`) abrem em um **visualizador de
  imagens** somente leitura com os mesmos botões −, +, **Ajustar** e **1:1**;
  Ctrl+roda do mouse aplica zoom.
- Arquivos `.svg` continuam sendo XML editável, mas ganham uma visualização
  **vetorial** ao vivo: ela é desenhada pelo canvas JavaFX do JSVG e redesenhada
  no tamanho em que é mostrada, então continua nítida em qualquer zoom em vez de
  ficar borrada acima de 200%, como acontece com um bitmap ampliado. Arquivos
  transparentes ganham um quadriculado por trás, então um ícone branco sobre
  fundo transparente fica visível em vez de parecer um painel vazio. Um SVG que
  não pode ser desenhado mostra a mensagem do parser e um link **Linha N, coluna
  M** para o erro, como a visualização de XML.
  Os selos do Markdown e todos os caminhos de exportação (PDF, impressão, Word, ODF) continuam rasterizando.
- Arquivos binários abrem como um [dump hexadecimal](/docs/editing#hex-viewer) somente leitura.

Com um PDF ou uma imagem na aba ativa, **Exibir: Ampliar texto**, **Reduzir
texto** e **Redefinir zoom do texto** (`view.textZoomIn`, `view.textZoomOut`,
`view.textZoomReset`) e as teclas deles aplicam zoom nele, como fazem os botões −, + e 1:1.

Toda visualização pode **exportar para PDF** pelo menu do botão direito, e *Arquivo:
Imprimir pré-visualização…* (`preview.print`) e *Arquivo: Exportar pré-visualização para
PDF…* (`preview.exportPdf`) agem sobre o tipo de visualização do arquivo ativo.
As visualizações de árvore e de resumo quebram as páginas entre as linhas, um
arquivo OpenAPI gera a exibição de documentação quando é ela que está sendo
mostrada, e um arquivo que não pode ser analisado não tem o que exportar até o
erro de sintaxe ser corrigido. Uma árvore muito longa para em 4.000 linhas e
avisa isso. As abas de imagem imprimem e exportam com *Arquivo: Imprimir…* e
*Arquivo: Exportar para PDF…*. Veja [Impressão e exportação para PDF](/docs/print-pdf).

---
title: "Visualização em tempo real de HTML"
description: "Abra uma página HTML no seu navegador a partir do servidor local do Editora e faça-a recarregar enquanto você digita, para arquivos locais, criptografados e remotos."
source: 4bfadb57a413
---

Parte de [HTML](/docs/html).

Em um arquivo HTML, um botão flutuante com um **globo**, no canto superior direito do editor,
abre a página em um navegador, servida por um pequeno servidor web dentro do Editora que
só esta máquina consegue acessar. A página recarrega enquanto você edita.

- **Pré-visualização HTML: Abrir no navegador** (`htmlPreview.open`) abre a página no
  navegador que você usou por último, ou no escolhido em Configurações.
- **Pré-visualização HTML: Abrir no navegador…** (`htmlPreview.openIn`) escolhe um dos
  navegadores detectados.
- A visualização vem **ativada por padrão**. Desative-a com **Ativar pré-visualização HTML
  ao vivo** no cartão **Pré-visualização HTML** em Configurações → Web, ou com *Exibir:
  Ativar/desativar pré-visualização HTML ao vivo* (`view.toggleHtmlPreview`). **Abrir a pré-visualização em**
  no mesmo cartão escolhe o navegador (o padrão do sistema até você escolher
  um).

O globo aparece em arquivos `.html`, `.htm` e `.xhtml` e em um arquivo que abre
como HTML pelas primeiras linhas ou pela modeline, não em templates nem em
[arquivos criptografados](#encrypted-files). Uma página nova, sem
título, precisa ser salva uma vez, para que as folhas de estilos e as imagens tenham uma pasta de onde
carregar: *Salva primeiro o arquivo HTML para que os seus recursos sejam carregados.*

A visualização acompanha um arquivo até o novo nome. Depois de **Salvar como**, **Criptografar
arquivo…** ou uma renomeação (pelo menu da aba ou pela árvore Projeto, incluindo uma pasta movida com
o arquivo dentro), o endereço antigo serve o arquivo do disco, ou nada
quando ele não existe mais, e o novo nome serve as suas edições; o site recarrega. Depois de
Criptografar arquivo…, o novo nome `.gpg` nunca é servido e as suas edições não chegam a nenhum dos
dois nomes (veja [Arquivos criptografados](#encrypted-files)).

## O que é servido

A visualização serve o **site** inteiro da página, para que os links `../css/site.css` e
`/img/logo.png` relativos à raiz carreguem. A raiz do site é:

- para um arquivo do projeto, a pasta do projeto;
- senão, a pasta encontrada subindo a partir da pasta do arquivo: a pasta mais próxima
  que contém um `index.html`, e daí para cima enquanto a pasta acima também
  contiver um. `site/blog/post.html` é servido a partir de `site/` quando tanto `site/` quanto
  `site/blog/` têm um `index.html`, e uma página salva mais acima, em Downloads
  ou em `~/src`, não é alcançada além de uma pasta sem um. A subida nunca entra
  na sua pasta pessoal ou acima dela, em Downloads, Desktop, Documents nem em uma pasta
  temporária;
- senão, a própria pasta do arquivo.

[Ir para a definição](/docs/html#following-links) em um link `/css/…`, a
[verificação da marcação](/docs/html#markup-checks) e o
[servidor de linguagem HTML](/docs/html-language-server) partem da mesma pasta,
e por isso abrem o arquivo que o navegador carrega, nestes casos:

- uma página do projeto, a não ser que o projeto seja a sua pasta pessoal, Downloads,
  Desktop, Documents ou uma pasta temporária: a visualização então usa as regras
  de um arquivo avulso, enquanto o Ctrl-clique e o servidor partem do projeto;
- uma página fora do projeto sem `package.json` nem `.git` na pasta dela ou
  em qualquer pasta acima (um na sua pasta pessoal ou acima dela não conta):
  os dois usam a raiz do site acima.

Quando uma página assim tem um `package.json` ou um `.git` acima dela, o Ctrl-clique e
o servidor partem dessa pasta, e a visualização continua servindo a raiz do site.
Os dois só coincidem quando essa pasta é a raiz do site; para uma página na pasta
`docs/` de um repositório, por exemplo, a visualização serve `docs/`, enquanto o
Ctrl-clique procura `/css/site.css` no topo do repositório.

Os endereços de pasta funcionam como em uma hospedagem estática: `/` e um link de pasta como
`blog/` servem o `index.html` dessa pasta, e `blog` sem a barra
redireciona para `blog/`. Não há listagem de pastas: uma pasta sem um
`index.html`, incluindo a raiz do site, não é encontrada.

Alguns arquivos nunca são servidos, peça a página o que pedir; eles respondem *not
found*:

- arquivos e pastas ocultos (`.env`, `.git/`, `.ssh/`, `.npmrc`…), exceto
  `.well-known`;
- chaves privadas: `*.pem`, `*.key` e arquivos no estilo `id_rsa` sem
  extensão ou terminados em `.pub`;
- repositórios de certificados e de senhas (`*.p12`, `*.pfx`, `*.kdbx`), estado e
  variáveis do Terraform (`*.tfstate`, `*.tfstate.backup`, `*.tfvars`),
  bancos de dados (`*.sqlite`, `*.sqlite3`, `*.db`), `credentials*.json` e
  `secrets.*`;
- [arquivos criptografados](#encrypted-files) (`*.gpg`, `*.asc`, `*.pgp`).

Uma página que você visualiza em uma pasta oculta, como `.github/` ou `.vitepress/`, é
servida com os arquivos da sua própria pasta, ainda sem os dotfiles e os
segredos que estão nela. Nada em `.git`, `.ssh`, `.gnupg`, `.aws`, `.docker`, `.kube`
ou em uma pasta `.env…` é servido, nunca.

Uma página que está diretamente na sua pasta pessoal, em Downloads, Desktop ou Documents
(também nas suas formas do OneDrive, em `~/OneDrive` ou nas pastas que `%OneDrive%`
nomeia no Windows), em uma pasta temporária (`/tmp`, `/var/tmp`, `/dev/shm`,
a `/private/tmp` do macOS e a do próprio sistema), ou na raiz de uma unidade, é
recusada, porque a pasta inteira seria servida: *… não é servida: o servidor de pré-visualização
expõe toda a pasta do arquivo. Move primeiro o arquivo HTML para uma pasta
própria.* Quando o projeto é a sua pasta pessoal, valem em vez disso as regras de um arquivo
avulso.

Vídeo e áudio tocam e permitem avançar e voltar (inclusive no Safari), porque os arquivos são transmitidos
com intervalos de bytes. Só as páginas HTML de até 20 MB e o texto não salvo dos arquivos
abertos são montados na memória do Editora, poucos de cada vez; todo o resto é
transmitido a partir do disco, inclusive arquivos de texto. Se algo solicitar essas páginas e
parar de lê-las, as outras páginas esperam no máximo 10 segundos pela sua vez e depois
respondem *503 Service Unavailable* em vez de travar; elas voltam a carregar quando essas
conexões se fecham. Os arquivos transmitidos e o recarregamento em tempo real não ficam parados. Um arquivo aberto
no [modo de arquivo grande](/docs/troubleshooting#performance), ou com mais de
cerca de 4 milhões de caracteres, é servido a partir do disco sem as edições não salvas. Cada
página mantém a sua própria codificação de caracteres.

## Recarregamento em tempo real

A página recarrega quando você a edita, quando a salva, e quando você edita ou salva
qualquer outro arquivo do site dela que esteja aberto no Editora: uma folha de estilos, um script,
outra página. Abrir um arquivo sem editá-lo não recarrega nada. As edições não salvas
são servidas enquanto você digita. Uma edição em uma folha de estilos só troca as
folhas de estilos da própria página, sem recarregar, então a página mantém a posição de rolagem e o estado;
folhas de estilos de uma CDN ou de outro site ficam como estão. Fechar um arquivo volta a
servi-lo a partir do disco. Arquivos alterados fora do Editora, como uma ferramenta de build gravando
`dist/`, não são observados.

Cada site visualizado tem o seu próprio endereço, com a sua própria porta em `127.0.0.1` e
o seu próprio caminho aleatório. O navegador mantém separados os sites em endereços diferentes, então
uma página que você visualiza depois, como uma baixada da internet, não consegue ler os arquivos
nem as edições não salvas de outro site. Visualizar uma página de um site já servido o reaproveita.
Até 32 sites são servidos ao mesmo tempo; passado esse número, o servido há mais tempo
para. Cada **Abrir** abre uma nova aba do navegador. As abas continuam funcionando até o
servidor parar: quando a visualização é desativada ou a janela se fecha. O endereço
muda toda vez que o servidor inicia. Uma aba cujo servidor parou espera um pouco
e depois diz *O servidor de pré-visualização do Editora parou. Abre a pré-visualização de novo
a partir do Editora.*

## Navegadores

O Editora detecta Safari, Google Chrome, Chromium, Firefox, Firefox Developer
Edition, Microsoft Edge, Brave, Vivaldi, Opera e Arc. No Linux ele também encontra
instalações Flatpak e Snap e outros navegadores web pelos seus lançadores de desktop: um
lançador da categoria `WebBrowser` (ou um que abre tanto endereços web quanto
arquivos HTML) que não está oculto e se destina ao seu desktop. Um lançador cujo
programa `TryExec` não existe mais não é listado, quer ele nomeie um programa do seu
`PATH`, quer um caminho como um AppImage ou um navegador em `/opt`, então um navegador que você
removeu sai do menu de navegadores e do Doctor. Um app que só abre links,
como um app de chat, não é listado. No Windows ele também encontra instalações por usuário. Um
navegador instalado depois aparece sem reabrir a janela. A linha **Navegadores
web** do Doctor lista o que foi encontrado.

Se o navegador que você escolheu não está mais instalado, **Abrir** usa o navegador padrão
do sistema e diz *Brave não foi encontrado, por isso o navegador padrão abriu
a pré-visualização em …*. A sua escolha é mantida, então Configurações → Web a mostra como *Brave
(não encontrado)* até você escolher outro ou reinstalá-lo.

## Mensagens de status

A barra de status diz o que aconteceu:

- *Abrindo em Firefox…*, depois *Pré-visualização HTML em http://127.0.0.1:…*.
- *Não foi possível iniciar o servidor de pré-visualização: …* para um problema do servidor.
- *Não foi possível abrir o navegador: …* para um navegador que não pôde ser iniciado.
- *Brave não foi encontrado, por isso o navegador padrão abriu a pré-visualização em …* quando o
  navegador escolhido não existe mais.
- *Firefox fechou logo (código de saída 1). A pré-visualização está em …*, com o
  endereço para abrir à mão.

## Arquivos criptografados

A visualização nunca serve um [arquivo criptografado](/docs/encrypted-files), porque
qualquer script que a página executa, inclusive um script de CDN ou de analytics, poderia ler
o que recebe. Uma página criptografada não tem globo, e os comandos de Pré-visualização HTML
dizem *A pré-visualização HTML ao vivo não serve arquivos cifrados: qualquer script da página
poderia ler o texto decifrado.* O texto descriptografado de um arquivo criptografado
que você tem aberto nunca chega à visualização, e o próprio arquivo criptografado não é
encontrado.

Isso também vale quando um arquivo passa a ser criptografado enquanto a visualização está rodando. Depois de
**Criptografar arquivo…**, o endereço antigo não serve mais as suas edições: serve o
arquivo não criptografado que ainda está no disco, se você o manteve, e nada depois que ele é excluído.
O texto que você digitou antes de criptografar e nunca salvou sem criptografia não é servido.

## Arquivos remotos

A visualização só serve arquivos locais. Um arquivo em um [host SFTP](/docs/remote) não tem
globo, e os comandos de Pré-visualização HTML dizem *A pré-visualização HTML ao vivo só serve
arquivos locais; este arquivo está em um anfitrião remoto.*

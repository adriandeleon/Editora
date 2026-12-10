---
title: Arquivos criptografados
description: "Abra, edite e salve arquivos .gpg, .pgp e .asc criptografados com GnuPG como o texto que eles contêm, escolha quem pode lê-los e assine e verifique texto, com o seu próprio gpg."
source: 3922f7f8a88d
---

O Editora abre arquivos criptografados com o [GnuPG](https://gnupg.org/) como o texto
que eles contêm e os salva criptografados de novo. Abra `notes.md.gpg` e você edita um
arquivo Markdown, com realce e visualização de Markdown; pressione Salvar e o arquivo
no disco é criptografado para as mesmas pessoas, no mesmo formato, de antes. O
texto puro nunca é gravado no disco, e o Editora o mantém fora dos lugares para onde
normalmente copiaria o texto de um arquivo aberto.

O Editora usa o `gpg` que você instalou, nesta máquina, com o seu próprio
chaveiro, as suas configurações de confiança, smartcards e cache de frases secretas. Ele nunca pede que você
exporte uma chave. Se o GnuPG ainda não estiver instalado, veja
[Instalar o GnuPG](#install-gnupg).

## Abrir um arquivo criptografado

Um arquivo cujo nome termina em `.gpg`, `.pgp` ou `.asc` e cujo conteúdo é uma
mensagem OpenPGP criptografada abre descriptografado. O nome sem a extensão de
criptografia decide a linguagem: `notes.md.gpg` é Markdown, `config.yaml.asc`
é YAML, `secrets.gpg` é texto simples. O Editora reconhece arquivos criptografados pelo
nome, então um arquivo criptografado com outra extensão abre como um arquivo comum
(binário).

Um arquivo `.asc` que não é uma mensagem criptografada abre como o texto que ele é. Quando
ele contém uma chave pública OpenPGP, um banner oferece **Importar chave**.

Quando você abre um arquivo criptografado, o GnuPG pode pedir a sua frase secreta (veja
[Frases secretas](#passphrases)). O Editora descriptografa em segundo plano; a aba mostra
**Descriptografando…** com um botão **Cancelar** até terminar.

### O cadeado e o item de status Criptografado

A aba de um arquivo criptografado tem um cadeado, e a barra de status mostra para quem o arquivo
está criptografado:

| Item de status | Significado |
| --- | --- |
| **Criptografado · 2** | Criptografado para as chaves públicas de duas pessoas. |
| **Criptografado · Frase secreta** | Criptografado com uma frase secreta. |
| **Criptografado · 2 (não salvo)** | Você alterou os destinatários; a alteração vale quando você salvar. |
| **Bloqueado** | A aba está bloqueada: o texto dela não foi descriptografado. |

Clique no item, ou execute **Criptografia: Mostrar detalhes da criptografia**
(`crypto.showInfo`), para ver o cartão de detalhes, **Criptografado com GnuPG**:

- **Pode ser lido por**: cada pessoa para quem o arquivo está criptografado, marcada como **Você** nas
  suas próprias chaves, e como **Verificada** ou **Não verificada** de acordo com as suas configurações
  de confiança do GnuPG. Uma pessoa cuja chave pública não está no seu chaveiro aparece como
  **Chave fora do chaveiro**; um arquivo com frase secreta mostra **Qualquer pessoa com a
  frase secreta**.
- **Arquivo**, **Formato** (**Binário (.gpg)** ou **ASCII armor (.asc)**) e
  **Assinatura**, quando o arquivo está assinado.
- **Recuperação após falha**: **Desativada em arquivos criptografados** (veja
  [O que o Editora mantém fora](#what-editora-keeps-out-of-an-encrypted-file)).

O cartão tem os botões **Alterar destinatários…**, **Remover a criptografia…** e **Bloquear
arquivo**.

![release.md.gpg aberto como Markdown com um cadeado na aba e Criptografado · 2 na barra de status, e o cartão Criptografado com GnuPG: Pode ser lido por Ada, marcada como Você e Verificada, e Sam, Verificada; Formato Binário (.gpg); Recuperação após falha Desativada em arquivos criptografados; e os botões Alterar destinatários…, Remover a criptografia… e Bloquear arquivo](/screenshots/docs/encrypted-details.png "Um arquivo Markdown criptografado e o seu cartão de detalhes.")

### Abas bloqueadas

Uma aba cujo arquivo não foi descriptografado está *bloqueada*: ela mostra o que aconteceu e o
próximo passo, em vez dos bytes do arquivo.

| A aba diz | Por quê | Botão |
| --- | --- | --- |
| *Você cancelou o pedido da frase secreta.* | Você fechou o pedido do GnuPG. | **Descriptografar** |
| *Essa frase secreta não abriu o arquivo.* | Frase secreta errada. | **Tentar de novo** |
| *Nenhuma das suas chaves abre este arquivo.* | O arquivo não está criptografado para nenhuma chave secreta desta máquina. | (nenhum) |
| *O GnuPG não tem como pedir sua frase secreta aqui.* | O gpg-agent não tem um pedido que possa mostrar. | **Descriptografar** (o Editora pergunta) |
| *O GnuPG não está instalado* | O Editora não encontra o `gpg`. A aba diz como instalá-lo no seu sistema. | **Abrir o Doctor**, **Definir o caminho do gpg…** |
| *O arquivo descriptografado não é texto.* | Uma imagem, um pacote compactado ou outro binário criptografado. | **Descriptografar para um arquivo…** |
| *Este arquivo é grande demais para descriptografar no editor.* | Maior que 8 MB. | **Descriptografar para um arquivo…** |
| *O GnuPG não conseguiu descriptografar o arquivo.* | Qualquer outro motivo; **Detalhes** mostra a mensagem do próprio GnuPG. | **Tentar de novo** |

Uma aba bloqueada normalmente também tem **Mostrar o texto criptografado**: um arquivo em ASCII armor mostra
o seu armor na aba, e um binário abre em uma exibição hexadecimal.

**As abas restauradas continuam bloqueadas.** As abas restauradas da sua última sessão ficam bloqueadas
até você descriptografá-las, para que a inicialização nunca peça
uma série de frases secretas. Uma aba assim diz *Pressione Enter para descriptografar. Fechar a aba
não salva nada.* Pressione Enter, ou clique em **Descriptografar**.

**Criptografia: Bloquear arquivo** (`crypto.lockFile`), também no menu de contexto da aba
e no cartão de detalhes, guarda um arquivo criptografado aberto: o texto dele sai da
memória até você descriptografá-lo de novo. Salve o arquivo antes; o Editora não bloqueia um
arquivo com alterações não salvas.

Quando um arquivo criptografado aberto muda no disco, o Editora o recarrega da forma habitual
e descriptografa o novo conteúdo.

![Uma aba bloqueada de vendor.yaml.gpg: um cadeado, vendor.yaml.gpg está bloqueado, Criptografado para Release Team, Nenhuma das suas chaves abre este arquivo, um botão Mostrar o texto criptografado e um link Detalhes; a barra de status mostra Bloqueado](/screenshots/docs/encrypted-locked.png "Um arquivo criptografado para outra pessoa continua bloqueado.")

## Criptografar um arquivo

**Criptografia: Criptografar arquivo…** (`crypto.encryptFile`) criptografa o arquivo ativo.
Ele fica em **Ferramentas ▸ Criptografia**, e como
**Criptografar…** no menu de contexto de uma aba e no menu de contexto de um arquivo na
árvore do projeto. Ele abre o [seletor de destinatários](#the-recipient-picker)
e depois grava o arquivo criptografado ao lado do original: `notes.md` vira
`notes.md.gpg`, ou `notes.md.asc` quando você escolhe o formato **ASCII armor (.asc)**.
A aba passa para o arquivo criptografado.

O original sem criptografia continua no disco até você decidir. Um banner avisa e oferece
**Mover o original para a lixeira** ou **Manter**; quando o Git rastreia o original, o
banner acrescenta que o Git também tem as versões anteriores dele. Quando o
[Histórico local](/docs/local-history) guarda cópias sem criptografia do
original, o banner diz quantas são e oferece **Excluir histórico…**, que pergunta
antes de excluí-las.

**Salvar como** com um nome terminado em `.gpg` ou `.asc` também criptografa: o Editora abre
o seletor antes de gravar. Uma aba sem título é criptografada dessa forma.

## O seletor de destinatários

O seletor escolhe quem pode abrir o arquivo. Ele tem dois modos, **Chaves públicas**
e **Frase secreta**.

**Chaves públicas** lista as chaves do seu chaveiro do GnuPG: as suas próprias chaves primeiro, depois
as pessoas para quem você criptografou mais recentemente, depois todos os outros por nome. Digite para
pesquisar por nome, e-mail ou ID da chave, mova-se com ↑ e ↓, selecione com Espaço, aceite
com Enter e cancele com Esc. Você pode escolher várias pessoas de uma vez; cada uma
pode abrir o arquivo com a sua própria chave secreta.

![O seletor Criptografar README.md no modo Chaves públicas: Ada Lovelace e Sam Rivera marcados e mostrados como chips, Release Team desmarcado, uma chave só de assinatura acinzentada no final, um menu Formato e um botão Criptografar para 2 pessoas](/screenshots/docs/encrypt-recipients.png "O seletor de destinatários com duas pessoas escolhidas; uma chave que só pode assinar aparece por último.")

- **A sua própria chave é incluída por padrão**, para que você possa abrir o arquivo de novo.
  Desative isso em [Configurações ▸ Criptografia](#settings) (**Incluir sempre minha
  chave**). Se você deixar a sua chave de fora, o seletor avisa *Você não vai conseguir
  abrir este arquivo.* e o botão dele passa a dizer **Criptografar sem minha chave**.
- **As chaves que você não verificou** aparecem como **Não verificada**. Quando você escolhe
  uma, o seletor mostra a impressão digital completa dela e pede que você a compare com
  o dono antes de compartilhar segredos.
- **As chaves que não podem criptografar** aparecem por último, com o motivo: **Expirada**,
  **Revogada**, **Desativada**, **Inválida** ou **Só assinatura**.
- **Importar chave pública…** adiciona uma chave a partir de um arquivo sem sair do seletor.

Sem nenhuma chave, o seletor avisa e oferece **Usar uma frase
secreta** e **Importar chave pública…**.

**Frase secreta** criptografa com uma frase secreta em vez de chaves (criptografia
simétrica): qualquer pessoa com a frase secreta pode abrir o arquivo. Digite-a duas vezes.
O Editora guarda a frase secreta na memória enquanto o arquivo está aberto, para que salvar
não pergunte de novo, e a esquece quando você fecha a aba.

Quando você criptografa um arquivo, o seletor também oferece o **Formato**: **Binário
(.gpg)** ou **ASCII armor (.asc)**, a forma em texto que você pode colar em um e-mail.

### Padrões da pasta: .gpg-id

Uma pasta pode indicar os seus destinatários padrão em um arquivo `.gpg-id`: um ID de chave ou
impressão digital por linha, o formato que o gerenciador de senhas [`pass`](https://www.passwordstore.org/)
usa. Quando você criptografa um arquivo que ainda não está criptografado,
o seletor começa com as pessoas do `.gpg-id` mais próximo, na pasta do arquivo ou
acima dela (mais a sua própria chave). Assim, um repositório de senhas aberto no Editora
criptografa as novas entradas para as mesmas pessoas que o `pass` usaria.

Para um arquivo neste computador, o seletor tem uma caixa de seleção **Usar estes destinatários em
novos arquivos de *pasta*/** que grava o `.gpg-id` da pasta.

### Mudar quem pode ler um arquivo

**Criptografia: Alterar destinatários…** (`crypto.changeRecipients`) abre o seletor
para o arquivo criptografado ativo, partindo dos destinatários atuais. A alteração
vale na próxima vez que você salvar (o botão do seletor diz **Aplicar ao salvar**,
e o item de status mostra *(não salvo)*). Executar **Criptografar arquivo…** em um arquivo que
já está criptografado faz o mesmo.

## Salvar um arquivo criptografado

**Salvar criptografa o arquivo de novo** para os seus destinatários, no seu formato (binário ou
ASCII armor), antes que qualquer coisa chegue ao disco: as etapas de backup e de segurança ao salvar
do Editora só veem os bytes criptografados.

**Um salvamento que não pode ser criptografado não grava nada.** A aba mostra um banner que
começa com *Não salvo.* e diz o porquê, por exemplo:

- *A chave pública de … não está no seu chaveiro, então o arquivo não pode ser criptografado
  para essa pessoa. Importe a chave ou altere os destinatários.*
- *Este arquivo abre com uma frase secreta que o Editora não tem. Escolha uma
  em Alterar destinatários.*
- *A chave de um destinatário não pode criptografar: expirou, foi revogada ou é só
  para assinar.*
- *O GnuPG não está instalado, então o arquivo não pôde ser criptografado.*

As suas edições ficam na aba; corrija a causa e salve de novo.

**Salvar como com um nome sem criptografia pergunta antes.** Salvar o texto de um arquivo criptografado com um
nome sem `.gpg`, `.pgp` ou `.asc` mostra *Salvar sem criptografia?*: o novo
arquivo é texto puro, que qualquer pessoa que possa ler a pasta pode ler. Clique em **Salvar
sem criptografia** para continuar; o original criptografado fica como está. Salvar
como com outro nome `.gpg` ou `.asc` mantém o arquivo criptografado, no formato que o
novo nome indica.

**Criptografia: Remover a criptografia…** (`crypto.removeEncryption`) faz o mesmo
de propósito: depois de perguntar, salva o texto como o arquivo sem criptografia ao lado
(`notes.md.gpg` → `notes.md`) e a aba passa a ser esse arquivo.

## Comandos de criptografia

Todos estes estão em **Ferramentas ▸ Criptografia** e na paleta de comandos. O modo de interface
simples não tem o menu Ferramentas, então ali eles ficam na paleta.

| Ação | Comando |
| --- | --- |
| Criptografar o arquivo ativo | `crypto.encryptFile` |
| Mudar para quem o arquivo ativo está criptografado | `crypto.changeRecipients` |
| Salvar o arquivo criptografado ativo como texto puro | `crypto.removeEncryption` |
| Bloquear o arquivo criptografado ativo | `crypto.lockFile` |
| Mostrar o cartão de detalhes da criptografia | `crypto.showInfo` |
| Criptografar o texto selecionado | `crypto.encryptSelection` |
| Descriptografar a mensagem em armor no cursor | `crypto.decryptBlock` |
| Gravar o conteúdo descriptografado em um arquivo | `crypto.decryptToFile` |
| Assinar em claro o texto ativo | `crypto.clearSign` |
| Gravar uma assinatura separada para o arquivo ativo | `crypto.signDetached` |
| Verificar uma assinatura | `crypto.verifySignature` |
| Importar chaves públicas para o seu chaveiro | `crypto.importPublicKey` |
| Descriptografar o arquivo bloqueado da aba ativa (o botão **Descriptografar** ou **Tentar de novo** dela) | `crypto.decryptLocked` |
| Interromper uma descriptografia em andamento | `crypto.cancelDecrypt` |
| Mover para a lixeira o original sem criptografia que o banner da aba indica | `crypto.trashOriginal` |
| Definir o programa `gpg` | `crypto.setGpgPath` |
| Alterar uma configuração de criptografia pela paleta | `crypto.changeSetting` |

Nenhum tem tecla padrão; atribua uma em [Mapas de teclas e atalhos](/docs/keymaps/).

### Parte de um texto

**Criptografia: Criptografar a seleção…** (`crypto.encryptSelection`) substitui o
texto selecionado por uma mensagem em ASCII armor para as pessoas que você escolher, por
exemplo um segredo dentro de uma nota ou de um e-mail que, fora isso, não é criptografado. Se o texto mudar
enquanto o GnuPG trabalha, nada é substituído.

**Criptografia: Descriptografar o bloco no cursor** (`crypto.decryptBlock`) descriptografa a
mensagem em armor (`-----BEGIN PGP MESSAGE-----` … `-----END PGP MESSAGE-----`)
em que está o cursor e mostra o texto dela em um cartão somente leitura **Mensagem descriptografada**
com **Copiar**, **Substituir o bloco pelo texto** e **Fechar** (`crypto.copyPeeked`,
`crypto.replacePeeked`). Substituir em um
arquivo criptografado é seguro: salvar criptografa o arquivo inteiro de novo. Substituir em um
arquivo sem criptografia coloca o segredo nesse arquivo como texto puro, e o cartão avisa.

**Criptografia: Descriptografar para um arquivo…** (`crypto.decryptToFile`) grava o conteúdo
descriptografado de um arquivo criptografado em um arquivo que você escolhe, para conteúdo que não é texto ou
que é grande demais para editar. Também funciona em uma aba bloqueada.

### Chaves

**Criptografia: Importar chave pública…** (`crypto.importPublicKey`) adiciona as chaves
públicas de um arquivo que você escolhe, ou do arquivo `.asc` aberto, ao seu chaveiro do GnuPG,
e diz quantas eram novas. Uma chave pública `.asc` aberta também oferece **Importar
chave** em um banner.

### Assinaturas

Assinar usa a sua chave secreta, então o GnuPG pode pedir a frase secreta dela.

- **Criptografia: Assinar texto em claro** (`crypto.clearSign`) envolve o texto ativo
  em uma assinatura em texto claro (`-----BEGIN PGP SIGNED MESSAGE-----`): o texto continua
  legível, e qualquer pessoa com a sua chave pública pode verificar que ele não mudou.
- **Criptografia: Assinar arquivo (assinatura separada)** (`crypto.signDetached`) grava
  `file.asc` ao lado do arquivo salvo, uma assinatura separada que outras pessoas podem verificar. Salve
  o arquivo antes, para que a assinatura corresponda ao que está no disco.
- **Criptografia: Verificar a assinatura** (`crypto.verifySignature`) verifica um
  texto assinado em claro, o arquivo ativo contra o `.asc` ou `.sig` ao lado dele,
  ou, em um arquivo de assinatura aberto, o arquivo que ele assina. O resultado indica quem assinou
  e diz se a assinatura é válida, se a chave dessa pessoa está verificada e
  se a assinatura ou a chave expirou ou foi revogada. Uma *Assinatura inválida*
  significa que o texto mudou depois de ser assinado.

## Frases secretas

Por padrão, **o GnuPG pede as frases secretas** com o pedido do próprio gpg-agent (o seu
*pinentry*), e o cache de frases secretas do GnuPG funciona como em um terminal.
O Editora nunca vê a frase secreta.

**O Editora pergunta** no seu próprio pedido, e entrega a frase secreta direto ao GnuPG
sem guardá-la, quando:

- o gpg-agent não consegue mostrar um pedido aqui, porque o pinentry dele precisa de um terminal ou
  não há nenhum. O pedido avisa.
- o arquivo está criptografado apenas com uma frase secreta. O Editora guarda essa frase secreta
  na memória enquanto a aba está aberta, para que salvar não pergunte de novo, e a esquece
  quando você fecha a aba.
- você escolhe **Editora** como **Pedido da frase secreta** em
  [Configurações ▸ Criptografia](#settings).

Para usar a janela do próprio GnuPG em vez de um pinentry de terminal, instale um pinentry
gráfico (`pinentry-mac`, `pinentry-gnome3` ou `pinentry-qt`) e defina
`pinentry-program` em `~/.gnupg/gpg-agent.conf`. A linha **Pedido da frase secreta** do Doctor
mostra qual deles o gpg-agent usa.

![O pedido Frase secreta do Editora sobre a aba de wifi.txt.gpg, um arquivo criptografado apenas com uma frase secreta: Digite a frase secreta de wifi.txt.gpg, um campo de frase secreta e os botões Cancelar e Descriptografar](/screenshots/docs/encrypted-passphrase.png "Um arquivo só com frase secreta: o próprio Editora pede a frase secreta.")

## O que o Editora mantém fora de um arquivo criptografado

Enquanto um arquivo criptografado está aberto, o Editora trata o texto dele como sensível e o mantém
fora de tudo o que normalmente gravaria ou enviaria para outro lugar:

- **Sem recuperação após falha.** O Editora não guarda uma cópia de recuperação das edições não salvas
  de um arquivo criptografado, então elas se perdem se o Editora travar. Salve com frequência, ou ative
  o salvamento automático. (Uma cópia feita antes de o arquivo ser criptografado é excluída.)
- **Sem histórico local.** Nada é registrado para arquivos criptografados. Um arquivo `.asc`
  que não é uma mensagem criptografada, como uma chave pública ou uma assinatura,
  é registrado como qualquer outro arquivo de texto.
- **Os marcadores e os pontos de interrupção** guardam só os números de linha, não o texto da linha.
- **Sem notas pessoais**: uma nota guarda uma cópia sem criptografia do texto a que
  se refere.
- **Sem servidores de linguagem**, a menos que você ative **Deixar os servidores de linguagem lerem
  arquivos criptografados** em Configurações ▸ Criptografia. Um servidor de linguagem recebe todo o
  texto descriptografado e pode guardá-lo nos seus próprios caches ou logs.
- **Sem agentes, clientes MCP ou ações de IA**: o agente embutido e os clientes MCP
  não conseguem ler o arquivo, e as ações de IA não enviam o texto dele para lugar nenhum.
- **Sem visualização em tempo real de HTML**: uma página criptografada não tem o globo, o texto descriptografado
  nunca chega ao servidor da visualização, e arquivos `.gpg`, `.asc` e `.pgp` nunca
  são servidos, já que qualquer script que uma página visualizada executa poderia lê-los. Isso
  inclui um arquivo que você criptografa enquanto a visualização está rodando: depois de **Criptografar arquivo…**,
  o endereço antigo serve só o arquivo sem criptografia deixado no disco, se você o manteve,
  nunca as suas edições (veja [Visualização em tempo real de HTML](/docs/html-live-preview#encrypted-files)).
- **Sem barras de alterações do Git nem blame**, sem visualizações de diagramas (elas são renderizadas por meio de
  arquivos temporários; os blocos Mermaid de um arquivo Markdown criptografado aparecem como código),
  e Substituir nos arquivos não reescreve arquivos criptografados que não estão abertos.
- **Exportar, imprimir e ferramentas externas perguntam antes**, uma vez por aba: exportar ou
  imprimir grava o texto sem criptografia, e uma ferramenta externa recebe o texto
  descriptografado.

Arquivos criptografados em um [host remoto](/docs/remote/), em um contêiner ou no WSL são
lidos e gravados como bytes criptografados; eles são descriptografados no seu computador, onde
estão as suas chaves.

## Configurações

**Configurações ▸ Criptografia**:

| Configuração | O que faz |
| --- | --- |
| **Caminho do gpg** | Deixe vazio para procurar o `gpg` no PATH e nas pastas de instalação habituais (GPG Suite, Gpg4win, Git for Windows). A página mostra qual `gpg` foi encontrado. |
| **Incluir sempre minha chave** | Ativada por padrão: um arquivo que você criptografa para outras pessoas também é criptografado para você. |
| **Pedido da frase secreta** | **GnuPG (gpg-agent)** (padrão) ou **Editora**. O Editora sempre pergunta nos arquivos só com frase secreta e sempre que o GnuPG não consegue mostrar o próprio pedido. |
| **Deixar os servidores de linguagem lerem arquivos criptografados** | Desativada por padrão. |

## Doctor

**Exibir: Doctor** tem uma seção **Criptografia** com duas linhas:

- **GnuPG**: o `gpg` que o Editora usa e a versão dele, ou *Não instalado. Só os arquivos
  criptografados precisam dele.*
- **Pedido da frase secreta**: o pinentry que o gpg-agent usa. Um aviso significa que o GnuPG
  não consegue mostrar o pedido dele no Editora (um pinentry de terminal, ou nenhum), então o Editora
  pergunta no lugar; o aviso diz como instalar um gráfico. Com **Editora**
  escolhido nas Configurações, a linha diz *O Editora pergunta (Configurações)*.

## Instalar o GnuPG

O GnuPG só é necessário para arquivos criptografados. Instale-o e depois reabra o arquivo (ou
clique em **Descriptografar**); se o Editora ainda não o encontrar, defina o **Caminho do gpg** em
Configurações ▸ Criptografia.

- **macOS**: `brew install gnupg` com o [Homebrew](https://brew.sh/), ou instale o
  [GPG Suite](https://gpgtools.org/), que inclui uma janela gráfica de frase
  secreta. O GnuPG do Homebrew normalmente vem com um pinentry de terminal, então o Editora
  pede as frases secretas por conta própria; para a janela do próprio GnuPG,
  `brew install pinentry-mac` e defina-o como `pinentry-program` em `~/.gnupg/gpg-agent.conf`.
- **Linux**: instale o pacote `gnupg`: `sudo apt install gnupg` no Debian
  e no Ubuntu, `sudo dnf install gnupg2` no Fedora. A maioria dos ambientes de desktop já o tem,
  com um pinentry gráfico.
- **Windows**: instale o [Gpg4win](https://www.gpg4win.org/). O Editora também encontra
  o `gpg` que vem com o Git for Windows.

Se você ainda não tem uma chave, crie uma com `gpg --full-generate-key` (ou o
Kleopatra no Windows, o GPG Keychain no macOS), ou criptografe com uma frase secreta
em vez disso.

## O plugin do GnuPG

A criptografia faz parte do Editora, não é um plugin. O plugin `gpg-tools` do registro
foi aposentado: veja [plugins aposentados](/docs/plugins#publishing).

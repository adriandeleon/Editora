---
title: Projetos, janelas e arquivos
description: "Projetos e várias janelas, a árvore do projeto, abas, salvar e reverter, codificações de arquivo e detecção de alterações externas."
source: d74d636e5b0a
---

**Nesta página:** [Projetos](#projects) · [Mapa do projeto](#project-map) ·
[Iniciar um projeto a partir de um modelo](#starting-a-project-from-a-template) ·
[Configurações que um projeto pode versionar](#settings-a-project-can-commit) ·
[Várias janelas](#multiple-windows) · [Abas](#tabs) ·
[Salvar e reverter](#saving-and-reverting) ·
[Codificações de arquivo](#file-encodings) ·
[Detecção de alterações externas](#external-change-detection). Os grupos de
editores, as janelas de ferramentas e os modos de foco estão em
[Disposição, janelas e modos de foco](/docs/workspace-layout);
[Histórico local](/docs/local-history) e [Pastas confiáveis](/docs/trusted-folders)
têm páginas próprias.

## Projetos

Um projeto é um espaço de trabalho de pasta única no estilo do VS Code: uma pasta
raiz mais a sua **própria sessão salva** (os arquivos abertos com cursores e
fixações, a aba ativa, os blocos recolhidos, a disposição dos grupos de editores
e a disposição das janelas de ferramentas). Os projetos vêm **ativados por
padrão**; Configurações → Espaço de trabalho os desativa.

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Abrir uma pasta como projeto | `project.open` | `C-x C-p` |
| Trocar de projeto | `project.switch` | `C-x p` |
| Novo projeto a partir de um modelo | `project.newFromTemplate` | (paleta) |
| Editar as configurações deste projeto | `project.editSettings` | (paleta) |

No [localizador de arquivos](/docs/navigation#the-file-finder) (`C-x C-f`), `C-d`
também abre como projeto a pasta destacada.

A janela de ferramentas **Projeto** mostra a árvore de pastas com navegação pelo
teclado, um filtro que pesquisa o projeto inteiro pelo nome do arquivo, ícones
por tipo de arquivo e ações no menu de contexto: novo arquivo, **nova pasta**,
novo a partir de modelo, renomear, mostrar, **Mostrar no mapa**, abrir terminal,
Mostrar histórico local, e preparar/reverter no Git. O menu de uma pasta também
tem **Localizar na pasta…** e Git ▸ **Mostrar histórico do Git**.
Digitar no filtro destaca a primeira correspondência, então Enter a abre e a
seta para baixo segue a partir dali. A **raiz do projeto também tem o seu próprio
menu** (sem renomear, para que você não mova o projeto inteiro).

O filtro pesquisa todos os arquivos do projeto, a qualquer profundidade, e nunca
lista
`.git`. Um caminho como `core/v1/types.go` restringe um nome comum. Pesquisar em
todos os lugares, a pesquisa do Mapa do projeto e o filtro da árvore compartilham uma
única lista dos arquivos do projeto, mantida em dia enquanto você trabalha, e
ordenam as correspondências da mesma forma: primeiro o nome como você o digitou,
depois o código-fonte do próprio projeto, depois o código de terceiros, depois
os testes. Assim, cada um deles encontra primeiro o mesmo arquivo.
Pelo teclado, **F2** renomeia e **Delete** exclui o arquivo selecionado, e a
**tecla Menu** ou **Shift+F10** abre o menu de contexto da linha selecionada
(também nas janelas de ferramentas Marcadores, Notas pessoais, TODO, Histórico
do Git e Estrutura). Renomear ou mover um arquivo ou uma pasta mantém os seus
marcadores, notas pessoais, pontos de interrupção, estado dos blocos recolhidos
e outras configurações por arquivo.
Os marcadores e as notas são separados por projeto. Fechar um projeto leva você
de volta à sessão global, sem projeto.

Uma pasta em outra máquina também pode ser um projeto: conectar-se a ela por
SFTP a abre como projeto em uma janela própria. Veja
[Pastas remotas como projetos](/docs/remote#remote-folders-as-projects).

**Delete** move os arquivos para a lixeira do sistema no Linux e no macOS, e a
confirmação diz o que vai acontecer. O Windows exclui permanentemente, assim como
acontece com qualquer arquivo que a lixeira não aceita; uma exclusão permanente
pergunta com **Cancelar** como botão padrão.

Selecione vários arquivos e pastas na árvore com Ctrl/Cmd-clique e Shift-clique,
e arraste-os para uma pasta para movê-los, com as abas abertas acompanhando o
novo caminho; um conflito de nomes é ignorado em vez de sobrescrito, e uma pasta
não pode ser movida para dentro da sua própria subárvore. Arrastar um único
arquivo o move na hora; arrastar uma **pasta** ou **vários itens** pergunta
antes. **Desfazer movimentação** no menu de contexto da árvore desfaz a última
movimentação por arrasto. **Delete** age sobre a seleção inteira de uma vez: os
arquivos não salvos recebem uma única decisão Salvar/Descartar/Cancelar antes de
o lote começar, e o Editora grava uma cópia no Histórico local de cada arquivo
de texto (até 5 MB) antes de remover qualquer coisa.

Os arquivos abertos em qualquer aba do editor levam um marcador na cor de
destaque na árvore; o arquivo ativo usa um marcador mais forte. O menu de um
arquivo ou de uma pasta também pode adicionar diretamente um marcador na
primeira linha ou uma nota pessoal, com indicadores compactos mostrando as duas
anotações.

Sem nenhum projeto aberto, a janela de ferramentas Projeto vira um explorador
**Pasta atual** com raiz na pasta do arquivo ativo, e acompanha a aba em foco
conforme você troca de arquivo. A janela do [Mapa do projeto](/docs/project-map)
não a acompanha: ela fica na pasta em que foi aberta.

### Mapa do projeto

O **Mapa do projeto** mostra o projeto em uma tela espacial, em uma janela
própria: colunas de pastas no estilo Miller, a estrutura de um arquivo, e
cartões de código somente leitura que respondem a Ir para a definição, Localizar
utilizações e as outras perguntas de código ao lado do mapa. Abra-o com **Mapa**
ao lado do campo de pesquisa da janela de ferramentas Projeto, com `Alt+Shift+1` (`⇧⌘1` no macOS, `C-c o m` no Emacs), ou com
`project.toggleMapView`. Veja [Mapa do projeto](/docs/project-map) para o guia
completo.

### Iniciar um projeto a partir de um modelo

**Novo projeto a partir de modelo** (`project.newFromTemplate`) cria uma nova
pasta a partir de um modelo de vários arquivos e a abre como projeto em uma
janela própria; veja
[Iniciar um projeto](/docs/snippets-templates#starting-a-project).

### Configurações que um projeto pode versionar

Um projeto pode trazer um arquivo `.editora/settings.json` com valores que
substituem os seus para qualquer pessoa que abra esse projeto, de modo que eles
viajam com o repositório:

- como os seus arquivos são editados: estilo de recuo, tamanho da tabulação,
  réguas (também por linguagem), quebra de linhas para código e para prosa,
  remoção de espaços no fim da linha e término dos arquivos com quebra de linha
  ao salvar, e o idioma da ortografia;
- o comando que cada ferramenta de compilação executa, e o programa dos
  depuradores de Java, Python e JavaScript;
- **qual servidor de linguagem executar para uma linguagem, e se deve
  executá-lo**, e as opções do servidor Bash, como os argumentos do ShellCheck e
  o estilo do shfmt
  (veja [Opções do servidor Bash](/docs/shell#bash-server-options)).

Um repositório pode então usar indentação de dois espaços e um servidor de
linguagem com JDK 17 enquanto outro usa tabulações e um com JDK 25, e ninguém
precisa mudar uma preferência global ao passar de um para o outro.

Os valores só valem depois que a pasta é de confiança: execute *Projeto: confiar
nas configurações deste projeto* (`lsp.trustProjectSettings`), ou use **Confiar na
pasta…** em Configurações. As regras do `.editorconfig` de um arquivo continuam
vindo antes dos valores do projeto.

Em uma janela de projeto, Configurações tem no topo uma opção **Editar configurações de Todos os projetos | Este projeto: nome**.
Escolha **Este projeto** (o título da janela passa então a nomear também o
projeto) para alterar os valores do projeto nas mesmas linhas que você usa para
os seus; a alteração é gravada em `.editora/settings.json`. Em **Todos os projetos**, uma linha
que o projeto define diz "Substituído por este projeto", e em **Este projeto**
ela diz "Definido para este projeto" e oferece **Usar a minha definição**.

**Projeto: editar as configurações do projeto…** (`project.editSettings`) cria o
arquivo com um exemplo e o abre. Aparência, mapa de teclas e fontes continuam
pessoais, porque fazer checkout de um repositório não deveria rearrumar o editor
de outra pessoa. A lista completa, as chaves do arquivo e as regras de confiança
estão em
[Configuração](/docs/configuration#inside-a-project). As configurações de
execução têm o seu próprio arquivo compartilhado, descrito em
[Execução e depuração](/docs/run-debug).

## Várias janelas

Com os projetos ativados, **cada projeto abre em uma janela própria**, com as
suas próprias abas, janelas de ferramentas e sessão. O seletor de projetos da
janela funciona como alternador de janelas: escolher um projeto põe o foco nessa
janela ou a abre. O conjunto de janelas abertas é lembrado e restaurado na
próxima inicialização. Com os projetos desativados, o Editora fica em uma única
janela.

Tudo em uma janela age sobre o projeto dessa janela, qualquer que seja a janela
que você usou por último: o Git, *Projeto: editar as configurações do projeto…*,
exportar e importar configurações de execução, onde um novo arquivo é proposto e
onde o localizador de arquivos começa, o `${projectName}` de um modelo,
variáveis de trecho como `$WORKSPACE_FOLDER`, a pasta de trabalho do agente de
IA, e a busca dos arquivos de um stack trace. Um arquivo recente que pertence a
outro projeto aberto abre na janela desse projeto.

Iniciar o Editora de novo enquanto ele está em execução passa a inicialização
para o editor em execução em vez de iniciar um segundo processo. Inicie com `--new-instance` quando
quiser um separado; veja a [linha de comando](/docs/cli).

## Abas

As abas podem ser arrastadas para mudar a ordem e podem ser **fixadas**. A faixa
de abas, o alternador e a lista Arquivos abertos mostram todos o mesmo marcador
de arquivo não salvo. Feche a última aba e o editor fica vazio (ele não recria
um buffer sem título). Dois arquivos abertos com o mesmo nome mostram a sua
pasta na aba
(`pom.xml · core`, `pom.xml · web`); o sufixo aparece quando o segundo abre e
some quando ele fecha.

As abas de imagem, PDF e hexadecimal são abas como quaisquer outras: o menu de
contexto delas tem Fechar, Fechar outras abas, Fechar todas as abas, Fechar abas
não modificadas, Fechar abas à esquerda e à direita, Mostrar no mapa, Mostrar no
gerenciador de arquivos, Abrir terminal aqui, Copiar caminho e Fixar aba, e uma
fixação é mantida depois de um reinício. Um diff, a revisão de um pull request,
uma visualização de Markdown, um terminal movido para o editor, Bem-vindo e
Doctor também têm as linhas de Fechar, depois das suas próprias. A dica de uma
aba é o caminho completo do arquivo e, abaixo dele, o seu status no Git ("Git:
modificado", "Git: não rastreado"), e as abas de imagem, PDF e hexadecimal são
tingidas por esse status como as abas do editor.

Um arquivo em que você só está *dando uma olhada*, por exemplo enquanto percorre
uma lista com as setas ou segue uma definição, cai em uma única **aba de
visualização** reutilizável, mostrada em itálico, de modo que navegar custa uma
aba em vez de uma por olhada. Editá-lo, ou abri-lo explicitamente, o torna
permanente. Veja
[abas de visualização](/docs/code-navigation#preview-tabs).

Fechou uma aba sem querer? **Buffer: Reabrir aba fechada** (`buffer.reopenClosed`)
traz de volta o arquivo cuja aba você fechou por último, com o cursor onde
estava. Execute-o de novo para a anterior, até as últimas 20 abas fechadas na
janela durante esta sessão. Um arquivo excluído desde então é ignorado, e um
arquivo que já está aberto de novo simplesmente recebe o foco. Ele conta as abas
que você mesmo fecha (o comando de fechar, *Fechar outras abas* e os outros
fechamentos do menu da aba, ou o **×** de uma aba), não as que somem quando uma
janela fecha ou você troca de projeto, e só traz de volta arquivos, não abas de
diff ou de visualização; uma aba de imagem, PDF ou hexadecimal volta no
visualizador em que estava. É `Ctrl+Shift+T` (`⇧⌘T` no macOS) nos
mapas de teclas do VS Code, do Sublime Text e CUA, e fica no menu **Arquivo**
abaixo de Abrir pasta. No IntelliJ IDEA, `Ctrl+Shift+T` continua sendo Ir para o
teste, então ali, como no mapa de teclas do Emacs, ele é um comando da paleta.

## Salvar e reverter

| Ação | Comando | Tecla do Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Salvar todos os arquivos modificados da janela | `file.saveAll` | `C-x s` | VS Code: Ctrl+K S |
| Descartar as alterações não salvas e ler o arquivo de novo | `file.revert` | (paleta) | — |

A coluna **Tecla do Emacs** é o mapa de teclas padrão do Emacs; **Outros mapas de
teclas** dá as combinações que os mapas de teclas CUA, Sublime Text, VS Code e
IntelliJ IDEA associam (— onde nenhum associa). No macOS, eles usam em geral ⌘
no lugar de Ctrl; a
[referência de atalhos](/keybindings) lista todos os mapas de teclas.

**Arquivo: Salvar tudo** salva todos os arquivos modificados abertos na janela,
em todos os seus grupos de editores, exatamente como *Arquivo: Salvar* faria para
cada um, então um arquivo que precisa de direitos de administrador, as correções
de Markdown ao salvar e a verificação de um arquivo alterado no disco se aplicam
todas. Os buffers sem título são ignorados. Quando termina, uma linha na barra de
status dá a contagem: quantos foram salvos, quantos não puderam ser e quantos
buffers sem título foram ignorados. No mapa de teclas do VS Code é `Ctrl+K S` (`⌥⌘S`
no macOS), e fica no menu **Arquivo** abaixo de Salvar como.

**Arquivo: Reverter arquivo** lê o arquivo de novo do disco. Ele só pergunta
antes quando isso descartaria alterações não salvas, e o
[Histórico local](/docs/local-history) guarda uma cópia delas. O cursor, a
posição de rolagem e os blocos recolhidos ficam onde estavam, e o arquivo é lido
na [codificação escolhida para ele](#file-encodings), se houver uma. Um buffer
sem título ou um arquivo que não existe mais no disco não tem para o que
reverter, e a barra de status avisa isso. Ele fica no menu **Arquivo** abaixo de
Salvar como administrador.

## Codificações de arquivo

O Editora lê um arquivo como UTF-8, a menos que uma marca de ordem de bytes ou
uma regra `charset` em um
[`.editorconfig`](/docs/editorconfig) diga outra coisa. Um arquivo que não é
válido nessa codificação ainda abre sem perder nenhum byte: ele é mostrado
através de um substituto de um byte (Windows-1252 ou ISO-8859-1), e a barra de
status desenha a sua codificação na **cor de aviso**, com uma dica dizendo que a
codificação real é desconhecida. Até você reabri-lo na sua codificação real, o
arquivo recusa um salvamento que o recodificaria. Se você digitar um caractere
que o substituto não consegue representar, a barra de status nomeia o caractere e a
sua linha, e o arquivo pode ser salvo de novo depois que ele for removido.

Clique na codificação na barra de status (*Buffer: Alterar codificação…*,
`buffer.chooseEncoding`) para corrigi-la, ou use pela paleta os dois comandos que
ela oferece:

| Ação | Comando |
| --- | --- |
| Ler o arquivo de novo em outra codificação | `buffer.reopenWithEncoding` |
| Escolher a codificação em que o arquivo é gravado | `buffer.saveWithEncoding` |

A lista põe primeiro cerca de 45 codificações comuns, agrupadas por escrita
(Unicode, ocidental, centro-europeia, cirílica, grega, turca, hebraica, árabe,
báltica, vietnamita, tailandesa, japonesa, chinesa, coreana e DOS), com
Shift_JIS, EUC-JP, ISO-2022-JP, GB18030, GBK, Big5, EUC-KR, windows-1251 e
KOI8-R entre elas, seguidas de todas as outras codificações disponíveis. A lista
é a mesma em todos os sistemas operacionais.

- **Reabrir com codificação…** lê o arquivo do disco de novo na codificação que
  você escolher. Se os bytes não forem válidos nela, nada muda, e a barra de
  status nomeia a primeira linha e a coluna que não puderam ser lidas. Com
  alterações não salvas, ele pergunta antes, e o Histórico local guarda uma
  cópia delas.
- **Salvar com codificação…** define a codificação em que o arquivo é gravado a
  partir do próximo salvamento, diga o `.editorconfig` o que disser. A aba aparece como
  modificada até você salvar; escolher a codificação que o arquivo já tem no
  disco a deixa limpa de novo. Se o texto contém um caractere que a codificação
  não consegue representar, o comando recusa e nomeia o caractere e a sua linha, e um
  salvamento que encontrar um caractere assim mais tarde também recusa, em vez de
  gravar UTF-8 em silêncio. Para um arquivo cuja codificação o Editora não
  conseguiu detectar, reabra-o primeiro na codificação certa.

A codificação que você escolhe é **lembrada para aquele arquivo**: ela é usada na
próxima vez que você o abrir, depois de um reinício e quando uma sessão é
restaurada, acompanha o arquivo quando você o renomeia, e também funciona para
[arquivos remotos](/docs/remote). Se mais tarde o arquivo deixar de ser válido
nessa codificação, o Editora esquece a escolha e avisa isso na barra de status.
Uma cópia de recuperação após uma falha mantém uma escolha que ainda não tinha
sido salva.

A janela de ferramentas **Informações do arquivo** (`tool.fileInformation`)
mostra a codificação do arquivo.

Nenhum dos três tem tecla padrão nem lugar no menu **Arquivo**; chegue a eles
pela barra de status ou pela paleta, e associe-os a teclas em Configurações →
Mapas de teclas se você os usa com frequência.

## Detecção de alterações externas

Quando um arquivo muda no disco sem você saber, o Editora percebe isso quando a
janela recebe o foco e quando você troca de aba, e pergunta se deve recarregar ou
manter a sua versão. Quando o buffer tem edições não salvas, a pergunta avisa
isso e **Manter a minha** é o padrão, então pressionar Enter mantém a sua versão;
sem edições não salvas, **Recarregar** é o padrão. A árvore do projeto também
analisa de novo ao receber o foco, para que os arquivos adicionados ou removidos
fora do editor apareçam, mantendo as suas pastas expandidas e a seleção, e uma
pasta é listada do zero cada vez que você a abre.

Um arquivo **excluído** fora do Editora mantém a sua aba e o seu texto: a aba é
marcada como não salva, a barra de status diz que o arquivo não existe mais no
disco, e o salvamento automático não o grava de volta. Salve-o você mesmo para
recriar o arquivo.

A pasta de um [projeto remoto](/docs/remote) é vigiada no seu host quando esse
host [pode executar comandos](/docs/remote#allowing-a-host-to-run-commands), de
modo que um
`git pull` ou um build ali atualiza a árvore do projeto, o Git, os servidores de
linguagem e um arquivo aberto que mudou, como em uma pasta local. Um host com `inotifywait`
informa as alterações na hora; os outros são verificados a cada poucos segundos.

Um projeto cujas ferramentas rodam em um contêiner é vigiado aqui, já que uma
pasta montada por bind é desta própria máquina. Um projeto dentro de uma
distribuição WSL é vigiado de dentro da distribuição enquanto as suas ferramentas
[rodam lá](/docs/remote#outside-changes-in-wsl),
porque o Windows não consegue vigiar o compartilhamento `\\wsl.localhost`.

## Mais sobre o espaço de trabalho

- [Disposição, janelas e modos de foco](/docs/workspace-layout): grupos de editores e duas vistas de um arquivo, a disposição das janelas de ferramentas, a página Bem-vindo, os modos de foco Zen e interface simples, e o contorno da janela e a barra de ferramentas.
- [Histórico local](/docs/local-history): cada salvamento armazenado na sua máquina, com rótulos, diffs em relação ao texto atual, restauração de uma versão ou de um arquivo excluído, e os seus limites.
- [Pastas confiáveis](/docs/trusted-folders): o que o Editora pergunta antes de executar o próprio código de uma pasta: builds, servidores de linguagem que carregam o build de um projeto, e esquemas que ele baixa.

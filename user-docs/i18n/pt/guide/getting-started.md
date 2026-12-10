---
title: Primeiros passos
description: "Instale o Editora, abra seu primeiro arquivo e aprenda o essencial de um editor feito para o teclado."
source: a4694eb0183f
---

Instale o Editora, abra uma pasta ou um arquivo e aprenda as poucas teclas que
o tornam rápido.

## Instalação

Cada versão tem pacotes nativos que trazem seu próprio runtime Java, então não
há mais nada para instalar. Baixe-os na
[página de versões](https://github.com/adriandeleon/Editora/releases/latest) (ou
no botão que detecta o sistema na [página inicial](/)), ou deixe um gerenciador
de pacotes baixar e atualizar o Editora para você.

| Seu sistema | Melhor opção | Também funciona |
| --- | --- | --- |
| Mac com Apple Silicon | [Homebrew](#package-managers), ou `Editora-<version>-macos-arm64.dmg` | |
| Mac Intel | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | O jar portátil |
| Debian, Ubuntu, Mint (x64) | O [repositório apt](#package-managers) | O `.deb`, o `.AppImage`, o `.tar.gz` |
| Fedora, RHEL, openSUSE (x64) | `Editora-<version>-linux-x64.rpm` | O `.AppImage`, o `.tar.gz` |
| Qualquer outro Linux (x64) | O `.AppImage` ou o `.tar.gz` | O jar portátil |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | O jar portátil |

Se você já tem o JDK 25, também há um jar portátil para Linux x64, Linux arm64
e Windows x64 (`Editora-<version>-linux-x64.jar` e assim por diante), executado
com `java -jar`; veja a [referência da linha de comando](/docs/cli). Cada jar é
compilado para sua plataforma, então pegue o que corresponde ao seu sistema.

### macOS

Baixe o `.dmg` para o seu Mac (`macos-arm64` para Apple Silicon, `macos-x64`
para Intel), abra-o e arraste o Editora para Aplicativos.

### Windows

Execute o `.msi` (x64). Ele instala o Editora para todos os usuários do
computador, por isso o Windows pede direitos de administrador. O instalador
permite escolher a pasta e adiciona um grupo no Menu Iniciar e um atalho na
área de trabalho.

### Linux

Escolha o formato que combina com o seu sistema. `.deb`, `.rpm` e `.AppImage`
são somente x64; o `.tar.gz` vem para x64 e arm64. No Debian e no Ubuntu, o
[repositório apt](#package-managers) instala o mesmo `.deb` e o mantém
atualizado.

```bash
# Debian / Ubuntu: adds an `editora` command and a menu entry
sudo apt install ./Editora-<version>-linux-x64.deb

# Fedora / RHEL / openSUSE: adds a menu entry; the launcher is /opt/editora/bin/editora
sudo dnf install ./Editora-<version>-linux-x64.rpm

# AppImage: no install step
chmod +x Editora-<version>-linux-x64.AppImage
./Editora-<version>-linux-x64.AppImage

# Tarball (x64 or arm64): adds an `editora` command and a menu entry
tar xzf Editora-<version>-linux-x64.tar.gz && cd editora-x86_64
./install.sh          # per-user  -> ~/.local/editora  (+ ~/.local/bin/editora)
sudo ./install.sh     # system    -> /opt/editora       (+ /usr/local/bin/editora)
./install.sh --uninstall   # remove it again
```

O tarball também roda no próprio lugar, sem instalar: `./Editora/bin/Editora`
a partir da pasta extraída. Para arm64, use `linux-arm64` no nome do arquivo e
`cd editora-aarch64`.

O `.deb` também adiciona uma segunda entrada de menu, *Editora Expert Mode*, que
abre um arquivo em uma janela com o mínimo de interface (veja
[modos de foco](/docs/workspace-layout#focus-modes)), e o torna o padrão de todo
o sistema para arquivos de texto e de código-fonte. A sua própria escolha por
usuário continua valendo, e os padrões anteriores são restaurados quando você
desinstala o pacote. Veja a [referência da linha de comando](/docs/cli) para
saber onde fica o inicializador em cada pacote.

### Gerenciadores de pacotes

Um gerenciador de pacotes baixa o Editora, verifica o download para você e
instala as novas versões junto com suas outras atualizações. A verificação de
atualizações do próprio Editora avisa que existe uma versão mais nova, e
**Atualizar o Editora** mostra o comando do gerenciador de pacotes; quem faz a
atualização é o gerenciador de pacotes.

**Homebrew (Mac com Apple Silicon).** O Editora é um cask no seu próprio tap. Os
Macs Intel usam o `.dmg` `macos-x64` acima.

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

O cask instala o mesmo aplicativo assinado e notarizado do `.dmg` em
Aplicativos.

**apt (Debian, Ubuntu e seus derivados, x64).** O Editora está no
[Vitrina](https://vitrina-project.dev), o repositório apt do Editora e de seus
aplicativos irmãos, assinado com a mesma chave de versão dos downloads (veja
[Verificar um download](#checking-a-download)). Adicione o repositório uma vez:

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://vitrina-project.dev/vitrina.asc | sudo tee /etc/apt/keyrings/vitrina.asc > /dev/null
sudo tee /etc/apt/sources.list.d/vitrina.sources > /dev/null <<'EOF'
Types: deb
URIs: https://vitrina-project.dev/apt
Suites: stable
Components: main
Architectures: amd64 arm64
Signed-By: /etc/apt/keyrings/vitrina.asc
EOF
sudo apt update
```

Depois:

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

Ele instala o mesmo `.deb` do download, então tudo o que foi dito sobre o `.deb`
acima vale. O Vitrina traz apenas a versão mais recente e recebe uma nova em até
um dia após a publicação. Um `.deb` que você instalou manualmente antes é
atualizado no lugar por `apt upgrade` assim que o repositório é adicionado.

Um pacote winget para o Windows está a caminho, mas ainda não está disponível;
até lá, use o `.msi`.

### Verifique se ele roda

Peça a versão ao inicializador instalado. Ele mostra a versão e sai sem abrir
uma janela:

| Pacote | Comando |
| --- | --- |
| `.deb`, apt, `.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS (`.dmg` ou Homebrew) | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version` (em um terminal novo, para que o `PATH` atualizado valha) |
| Jar portátil | `java -jar Editora-<version>-<platform>.jar --version` |

Depois, inicie o Editora pelo seu menu, pelo Launchpad ou pelo Menu Iniciar.
**`View: Doctor`** (no menu Ferramentas) lista as ferramentas que ele encontrou
no seu sistema; veja [Doctor](/docs/doctor).

### Primeira execução

O aplicativo para macOS é assinado com um certificado Developer ID e notarizado
pela Apple. Na primeira vez que você o abre, o macOS pergunta uma vez se deve
abrir um aplicativo baixado da Internet; clique em **Abrir**.

O instalador do Windows **não é assinado**, então o SmartScreen bloqueia o
`.msi` até você permitir, e o aviso de administrador que vem em seguida mostra
o editor como *Desconhecido*. Os passos estão em
[Solução de problemas](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

### Verificar um download

Cada versão lista o SHA-256 de todos os arquivos em `checksums_sha256.txt`.
Baixe-o na mesma pasta do arquivo e depois:

```bash
# Linux
sha256sum --ignore-missing -c checksums_sha256.txt

# macOS
grep macos-arm64.dmg checksums_sha256.txt | shasum -a 256 -c   # macos-x64.dmg on Intel
```

```powershell
# Windows (PowerShell): prints True when the file matches
$f = "Editora-<version>-windows-x64.msi"
(Get-FileHash $f).Hash -eq ((Select-String $f checksums_sha256.txt).Line -split '\s+')[0]
```

Cada download para Linux (`.deb`, `.rpm`, `.AppImage` e `.tar.gz`) vem com uma
assinatura OpenPGP ao lado (`.asc`), feita com a chave de versão anexada à
versão como `editora-signing-key.asc` (impressão digital
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`):

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

O `.rpm` e o `.deb` também são assinados internamente, para `rpm -K`, dnf e
`debsig-verify`.

Cada arquivo de versão também tem um atestado de procedência do build: um
registro assinado de que o arquivo foi compilado pelo fluxo de trabalho de
versão do repositório do Editora a partir do commit marcado com a tag. Para o
`.msi` do Windows, essa é a única assinatura. Com a
[GitHub CLI](https://cli.github.com/), em qualquer sistema:

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

Use o nome do arquivo que você baixou; o comando é o mesmo para o `.dmg`, os
pacotes Linux e os jars.

### Atualizar e remover

O Editora procura uma versão mais nova no máximo uma vez por dia, e a barra de
status passa a mostrar **Atualização: X.Y.Z**. Clique nela, ou em **Atualização
disponível** em Sobre, ou execute **Ajuda → Atualizar o Editora**
(`help.updateEditora`), para ver as notas da versão e como atualizar esta cópia
do Editora. **Ajuda → Verificar atualizações** pergunta na hora e abre o mesmo
painel quando encontra uma versão mais nova. O Editora sabe como foi instalado
(Homebrew, o `.dmg`, o `.msi`, o repositório apt, um `.deb`, um `.rpm`, o
AppImage, um tarball ou um jar) e mostra a linha correspondente da tabela
abaixo:

- **Para um gerenciador de pacotes,** o comando, com **Copiar comando**.
- **Para um download,** um botão **Baixar** para o arquivo feito para o seu
  sistema e processador.

O Editora não instala nada nem executa o comando por você, e nunca substitui
arquivos que pertencem a um gerenciador de pacotes.

| Pacote | Atualizar | Remover |
| --- | --- | --- |
| macOS `.dmg` | Arraste o novo Editora para Aplicativos e substitua o antigo | Mova o Editora de Aplicativos para a Lixeira |
| Cask do Homebrew | `brew upgrade --cask editora` | `brew uninstall --cask editora` (`~/.editora/` permanece) |
| Windows `.msi` | Execute o novo `.msi`; ele substitui a versão instalada | Nas Configurações do Windows, **Aplicativos → Aplicativos instalados**, depois **Desinstalar** no Editora |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| Repositório apt | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | Substitua o arquivo pelo novo | Exclua o arquivo |
| `.tar.gz` | Extraia o novo tarball e execute o `./install.sh` dele (com `sudo` para uma instalação no sistema) | `./install.sh --uninstall` (com `sudo` para uma instalação no sistema) |
| Jar portátil | Substitua o jar | Exclua o jar |

Remover o Editora deixa suas configurações na
[pasta de configuração](/docs/configuration) (`~/.editora/`); exclua essa pasta
também para removê-las.

### Ou execute a partir do código-fonte

Requer JDK 25+. O Maven wrapper vem incluído (use `mvnw.cmd` no Windows).

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## Abrir uma pasta ou um arquivo

Uma instalação nova abre na página **Bem-vindo**. No topo, ela pergunta **Que
teclas conhecem os seus dedos?**: clique em Emacs, CUA, Sublime Text, VS Code ou
IntelliJ IDEA e todos os atalhos do Editora acompanham, ou em **Manter Emacs**.
Ela pergunta uma vez; [Escolha seu mapa de teclas](#choose-your-keymap) abaixo
muda isso depois. Logo abaixo, **Procurar novas versões?** pergunta se o Editora
pode consultar o GitHub uma vez por dia em busca de uma versão mais nova
(**Procurar todos os dias** ou **Não procurar**); nada é enviado até você
responder, e **Configurações → Avançado** muda isso depois. Os botões abaixo
desses são o caminho mais rápido para começar:

- **Abrir pasta…** abre uma pasta como projeto, com sua árvore de arquivos na
  janela de ferramentas Projeto. Um clique abre a caixa de diálogo de pastas do
  seu sistema; o atalho abre o prompt de pastas do próprio Editora, onde você
  digita o caminho. Essa é a forma habitual de trabalhar em uma base de código;
  cada projeto ganha sua própria janela e lembra seus arquivos abertos.
- **Abrir arquivo…** abre um único arquivo.
- **Novo arquivo** começa um buffer vazio, e **Clonar repositório Git…** baixa
  um repositório e o abre.

Cada um desses também é um comando na paleta. Reabra a página a qualquer
momento com **Ajuda → Página de boas-vindas** ou *Exibir: Página de boas-vindas*
na paleta.

![A aba Bem-vindo com o logotipo do Editora, uma lista Iniciar (Novo arquivo, Abrir arquivo, Abrir pasta como projeto, Clonar repositório Git, Paleta de comandos) com atalhos, e as listas de Projetos recentes e Arquivos recentes](/screenshots/docs/welcome.png "A página de boas-vindas: abra uma pasta ou um arquivo, e mude o mapa de teclas ou o tema na mesma página.")

A página também mostra o mapa de teclas e o tema em uso; clique em qualquer um
deles para mudá-lo. O Editora começa com o mapa de teclas Emacs, então os
atalhos aparecem como `C-x C-f` (Ctrl+X, depois Ctrl+F) e `M-x` (Alt+X).
Escolha ali o mapa de teclas VS Code, IntelliJ, Sublime ou CUA se preferir, e
todos os atalhos exibidos passam para a notação da sua plataforma. Veja
[Mapas de teclas](/docs/keymaps).

Iniciar o Editora de novo enquanto ele está em execução não abre um segundo
editor: a inicialização vai para o que já está rodando. E se o editor alguma vez
parar sem fechar normalmente, a próxima inicialização oferece de volta suas
edições não salvas; veja
[recuperação após falha](/docs/undo-history#crash-recovery).

## Escolha seu mapa de teclas

O Editora vem com cinco mapas de teclas: **Emacs** (o padrão), **CUA**,
**Sublime Text**, **VS Code** e **IntelliJ IDEA**. A página de boas-vindas
pergunta qual na primeira execução. Para mudar depois: abra Configurações (a
engrenagem na barra de ferramentas, ou "Configurações" na paleta), vá até
**Mapas de teclas** e escolha um. A mudança é imediata, e todos os atalhos
exibidos nos menus, nas dicas e na paleta acompanham. Veja
[Mapas de teclas e atalhos](/docs/keymaps).

### Como ler a notação das teclas

Esta documentação escreve as combinações do mapa de teclas Emacs à maneira do
Emacs:

- `C-` é **Ctrl**, `M-` é **Alt** (**Option** no macOS), e `S-` é
  **Shift**. Então `M-x` é Alt+X e `C-S-f` é Ctrl+Shift+F.
- Um espaço separa os passos de uma sequência: `C-x C-f` é Ctrl+X, depois Ctrl+F.
- `C-g` cancela uma sequência digitada pela metade.

## Começando a usar

O Editora é feito para o teclado. Estes atalhos colocam você em movimento:

| Faça isto | Mapa de teclas Emacs | Mapa de teclas VS Code |
| --- | --- | --- |
| Abrir a paleta de comandos (está tudo aqui) | `M-x` | `Ctrl+Shift+P` ou `F1` |
| Abrir um arquivo (pelo caminho; no VS Code, pelo nome no projeto) | `C-x C-f` | `Ctrl+P` |
| Salvar | `C-x C-s` | `Ctrl+S` |
| Ir para um símbolo no arquivo | `M-g i` | `Ctrl+Shift+O` |
| Alternar entre arquivos abertos | `C-x b` | (paleta) |
| Procurar no arquivo atual | `C-s` | `Ctrl+F` |
| Pesquisar em todos os lugares | `M-S-x` | `Ctrl+Shift+E` |
| Alternar um marcador | `C-c m` | (paleta) |
| Abrir as Configurações | (paleta) | `Ctrl+,` |

No macOS, o mapa de teclas VS Code usa `Cmd` onde a tabela mostra `Ctrl`. Os
mapas de teclas CUA, Sublime Text e IntelliJ IDEA diferem em alguns pontos; a
página [Atalhos de teclado](/keybindings) tem uma aba para cada um.

Não decore estes atalhos. Abra a paleta, digite algumas letras do que você
quer e execute. Cada entrada mostra sua tecla, então você aprende os atalhos
pelo caminho. A lista completa fica nas páginas [Comandos](/commands) e
[Atalhos de teclado](/keybindings).

![A paleta de comandos sobre um arquivo Java com fold digitado: View: Fold, Fold All, Toggle Fold e Fold Level 1 a 5, cada um com seu atalho, a descrição da linha destacada embaixo e uma linha de dica com as teclas](/screenshots/docs/command-palette.png "Digite algumas letras na paleta e os comandos correspondentes aparecem com suas teclas.")

Se você ainda não sabe *qual* seletor contém o comando, o arquivo ou o símbolo
que você quer, execute **Pesquisar em todos os lugares** e digite o nome. Veja
[Navegação e pesquisa](/docs/navigation#search-everywhere).

Se você prefere explorar a lembrar, também há uma **barra de menus** (Arquivo /
Editar / Procurar / Exibir / Navegar / Código / Executar / Git / Ferramentas /
Janela / Ajuda) construída sobre os mesmos comandos, com cada item mostrando seu
atalho atual. O menu **Ajuda** leva à documentação da versão que você está
usando e tem **Atalhos de teclado** (as teclas de todos os comandos,
pesquisáveis e alteráveis) e **Página de boas-vindas**. F10 abre a barra de
menus nos mapas de teclas Emacs e IntelliJ IDEA, e Ctrl+Shift+F10 nos outros;
veja
[Menus e botões pelo teclado](/docs/keymaps#menus-and-buttons-from-the-keyboard).

Um comando que não pode ser executado agora continua listado e esmaecido em vez
de desaparecer, seja porque seu recurso está desligado, seja porque não há nada
sobre o que ele possa agir. Passe o mouse sobre uma linha esmaecida e ela diz
qual é o caso e indica o comando que resolveria. O mesmo vale na barra de menus,
nos menus de clique direito e nas listas suspensas: passar o mouse sobre uma
linha acinzentada mostra o motivo, um leitor de tela o anuncia junto com a
linha, e escolher a linha o mostra na barra de status. (No macOS, a barra de
menus é a do sistema, e ali a linha fica apenas desativada.)

## Deixe do seu jeito

- **Temas e fontes**: abra as Configurações e vá até Aparência. Editora Light e
  Dark são o par padrão. **Sistema** segue a configuração clara ou escura do seu
  sistema, um par High Contrast tem contraste de 7:1 ou melhor, e mais temas e
  cinco fontes incluídas estão nos seletores. Veja
  [Temas e fontes](/docs/themes-fonts).
- **Mapa de teclas**: troque de mapa de teclas na hora em
  **Configurações → Mapas de teclas**, ou reatribua comandos individuais. Veja
  [Mapas de teclas e atalhos](/docs/keymaps).
- **Projetos**: ativados por padrão. *Projeto: Abrir pasta…* (`C-x C-p` no mapa
  de teclas Emacs) abre uma pasta como espaço de trabalho, cada uma em sua
  própria janela, e **Novo projeto a partir de modelo** cria um do zero. Veja
  [Projetos, janelas e arquivos](/docs/workspace).

## Ativar os recursos maiores

**Desligados até você ativá-los** estão os recursos que executam código ou
acessam a rede. Ative os que quiser nas Configurações:

- **[Plugins](/docs/plugins)**.
- **[Assistência de IA](/docs/ai)** e o **[Servidor MCP](/docs/mcp)**.
- **[Sincronização de configurações](/docs/settings-sync)**, para compartilhar
  trechos, abreviaturas, modelos, seu dicionário e os atalhos que você alterou
  entre computadores (o mapa de teclas que você usa não é sincronizado).

**Ligados, mas adormecidos até que sua ferramenta esteja instalada** é o grupo
maior: **[Git](/docs/git)**, **[GitHub](/docs/github)**,
**[servidores de linguagem](/docs/lsp)**, **[depuração](/docs/debugging)**,
**[Mermaid](/docs/markdown#mermaid-diagrams)**,
**[diagramas](/docs/diagrams)** e **[Typst](/docs/typst)** vêm ativados por
padrão, e seus botões e painéis aparecem assim que o Editora encontra o comando
de que precisam (`git`, `gh`, um servidor de linguagem, um adaptador de
depuração, `mmdc` e assim por diante). Um arquivo cujo servidor de linguagem
está faltando mostra uma faixa que oferece instalá-lo. Execute
*Exibir: Doctor* para ver o que foi encontrado; veja
[Doctor](/docs/doctor).

Em uma pasta em que você não [confiou](/docs/trusted-folders), um servidor de
linguagem que precisaria executar o build do projeto para carregá-lo fica
esperando: o Java inicia sem o build Maven ou Gradle, e os servidores de Kotlin,
Scala, Rust, Ruby, C# e Clojure iniciam quando você clica em **Confiar na pasta**.

Os projetos, o **[Cliente HTTP](/docs/http-client)**, a
**[visualização de HTML](/docs/html-live-preview)** e as
**[Notas pessoais](/docs/bookmarks-notes)** vêm ativados desde o início e não
precisam de mais nada.

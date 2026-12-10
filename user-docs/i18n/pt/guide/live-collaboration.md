---
title: Live Collab
description: "Edite o mesmo projeto com outras pessoas em tempo real, cada uma no seu próprio Editora, com os cursores, os nomes e os recursos de linguagem delas — sem conta e sem servidor nosso."
source: f4feeb5c2ce2
---

O Live Collab permite que várias pessoas editem os mesmos arquivos ao mesmo
tempo, cada uma na sua própria cópia do Editora, no seu próprio computador.
Todos veem os cursores e as seleções dos outros na cor de cada um, com o nome, e
o que alguém acabou de digitar fica tingido por um momento.

Uma pessoa **hospeda**: o projeto e os arquivos dela são os que estão sendo
editados, salvos no disco dela. As outras **entram** com um link de convite e uma
chave SSH. Não há conta do Editora nem servidor do Editora: os convidados se
conectam diretamente ao anfitrião, ou por meio de um host SSH em que todos vocês
podem fazer login, e a conexão é criptografada de ponta a ponta.

| Ação | Comando |
| --- | --- |
| Compartilhar o projeto desta janela | `collab.shareProject` |
| Compartilhar o projeto por meio de um host SSH | `collab.shareProjectSsh` |
| Compartilhar só o arquivo ativo | `collab.share` |
| Copiar um novo convite | `collab.copyInvite` |
| Entrar | `collab.join` |
| Parar de compartilhar, ou sair | `collab.stop` |
| A janela de ferramentas Live Collab | `tool.collaboration` |

## Hospedar

Abra o projeto e execute **Live Collab: compartilhar projeto**. O Editora começa a
escutar e copia um link de convite para a área de transferência; envie-o a um
convidado. Cada link serve para uma pessoa, uma vez, por dez minutos: **Copiar
convite** gera outro.

Quando um convidado chega, o Editora pergunta se você quer deixá-lo entrar: como
**editor**, como **observador** que só assiste, ou de jeito nenhum. Ele mostra o
nome que a pessoa deu e a impressão digital da chave SSH dela, e pode lembrar a
chave para que a mesma pessoa entre da próxima vez sem perguntar. Um convidado
espera três minutos pela sua resposta; depois disso a pergunta fecha, e
respondê-la tarde não deixa ninguém entrar. Um
nome com quebras de linha ou outros caracteres de controle é limpo, e um que tem
o `·` do nome de um agente de IA o perde, para que nenhum convidado possa se
passar pelo agente de alguém.

Os convidados chegam ao seu computador pelo endereço que está no convite: na
mesma rede, por uma VPN ou pelo Tailscale, ou por meio de um host SSH (abaixo).
O Editora escolhe o endereço local da rede pela qual o seu computador chega à
internet, pulando as pontes de contêineres e de máquinas virtuais
(`docker0`, `virbr0`,
`vboxnet0`…); Configurações → Live Collab define outro, e a porta.

### O que os convidados podem ver

Os convidados navegam pelas pastas do seu projeto na janela de ferramentas Live
Collab e abrem arquivos dali. Eles nunca veem:

- o que o Git ignora (os seus arquivos `.gitignore`, inclusive os aninhados, e
  `node_modules`),
- os arquivos `.git`, `.env` e `.env.*`, as pastas `.ssh` e `.gnupg`,
- chaves, credenciais e arquivos criptografados,
- links, nem nada fora do projeto, com qualquer grafia (outra combinação de
  maiúsculas e minúsculas no macOS e no Windows chega ao mesmo arquivo, e é
  verificada como o arquivo no disco).

Um arquivo que um convidado abre abre do seu lado como uma aba em segundo plano,
que fecha de novo quando nenhum convidado tem mais o arquivo aberto (ou você para
de compartilhar), a menos que você tenha olhado para ela ou ela tenha alterações
não salvas. Um convidado pode ter até 64 arquivos abertos ao mesmo tempo. Salvar
é com você:
**Salvar** na aba de um convidado pede que você salve, com as suas configurações
(codificação, finais de linha, formatar ao salvar), e a aba do convidado mostra
quando a sua cópia tem alterações não salvas. Fechar a aba de um arquivo do seu
lado encerra as cópias desse arquivo dos convidados.

Um convidado não pode salvar um arquivo que executa código no seu computador
quando é salvo: scripts de build e wrappers (`build.gradle`, `settings.gradle`, `pom.xml`,
`package.json`, `Cargo.toml`, `build.rs`, `Makefile`, `*.sbt`…) e os arquivos em
`.editora/`, `.vscode/` e `.mvn/`. Os editores ainda podem alterá-los; as edições
ficam na sua cópia não salva, a barra de status diz quem pediu, e você as
verifica e salva por conta própria.

### Por meio de um host SSH

Quando os seus convidados não conseguem chegar ao seu computador, execute **Live
Collab: compartilhar projeto através de um anfitrião SSH…** e informe um host SSH em
que você e eles possam fazer login:
`host`, `user@host:port`, ou um `Host` do seu `~/.ssh/config`. O Editora faz login
como faz para [arquivos remotos](/docs/remote) e encaminha uma porta desse host
para a sua sessão; o convite nomeia o host. Cada convidado faz login ali com a
sua própria conta.

Nada é instalado nessa máquina e nenhuma porta é aberta para a rede. O host SSH
só vê tráfego criptografado e não pode se passar por você: o convite fixa o
certificado da sua sessão. Ele precisa permitir o encaminhamento TCP, como o
OpenSSH faz por padrão. Se a sua conexão SSH cair, o Editora faz login de novo e
mantém a mesma porta, então os convites que você já enviou continuam valendo.

## Entrar

Copie o link de convite, execute **Live Collab: participar**, e confira o link, o
seu nome e a chave SSH que prova quem você é (do seu agente SSH ou de `~/.ssh`).
Quando o anfitrião deixar você entrar, a janela de ferramentas Live Collab
mostra os arquivos do projeto; abra-os dali (`Enter`, um clique duplo, ou clique
com o botão direito ▸ Abrir).

As suas abas são cópias: os arquivos ficam no computador do anfitrião. O
autocompletar, o hover, ir para a definição, as referências, o resumo, o
recolhimento de blocos, o realce semântico, as dicas embutidas e os problemas
vêm todos do servidor de linguagem do **anfitrião**, como se o projeto fosse
seu. O que alteraria arquivos que o anfitrião não mostrou a você — renomear,
correções rápidas, formatação — não é oferecido aos convidados. Ir para a
definição dentro de uma biblioteca abre o código-fonte dela somente leitura: só
um arquivo-fonte em uma pasta de dependência ou de toolchain (`node_modules`, `~/.m2`, `~/.gradle`,
`~/.cargo`, `site-packages`…), nunca um arquivo que o seu compartilhamento oculta
nem um arquivo de credenciais como `gradle.properties` ou `settings.xml`.

Se a sua conexão cair, o Editora tenta se reconectar por dois minutos e retoma
todos os arquivos que você tinha abertos, sem perder nada.

## Quem está onde

A janela de ferramentas Live Collab lista todos na sessão, o arquivo em que cada
um está e o seu papel. As abas compartilhadas, e os arquivos na árvore de um
projeto em que você entrou, levam um ponto na cor de cada pessoa que está ali.

- **Seguir** abre o arquivo em que alguém está e mantém o cursor dessa pessoa à
  vista. Digitar ou clicar no editor para de seguir.
- **Remover** (só o anfitrião) desconecta um convidado, que não pode se
  reconectar sem um novo convite; o Editora pergunta antes. Um convidado cuja
  conexão caiu aparece como **a religar**, e também pode ser removido.
- **Parar de compartilhar** encerra a sessão para todos; **Sair** a encerra para
  você.

## Agentes de IA

Um agente de IA trabalhando por meio do seu Editora — o Claude Code ou outro
cliente do [servidor MCP do Editora](/docs/mcp), ou o painel Agente de IA — participa
da sessão como um participante próprio. Quando ele edita um arquivo
compartilhado, todos veem o texto dele tingido na sua própria cor, o seu cursor
com o seu nome, como
**Claude Code · Hana**, e uma linha para ele na janela de ferramentas Live Collab
que diz de quem é o agente. Você pode segui-lo como qualquer outra pessoa.

Um agente sempre leva o nome da pessoa por meio de cujo Editora ele trabalha,
então não pode se passar por outra pessoa. Ele sai da sessão quando essa pessoa
sai, e não tem um botão Remover próprio: remover a pessoa remove os agentes
dela. O agente de um convidado só pode editar se o convidado for editor, não
observador.

## Configurações

Configurações → Live Collab:

- **O seu nome**: o que os outros veem. Em branco, usa o seu nome de autor.
- **Chave SSH para se juntar**: a chave que Live Collab: participar seleciona
  primeiro.
- **Porta** e **Escutar em**: onde a sua sessão escuta quando você hospeda (`0`:
  qualquer porta livre; em branco: todas as interfaces de rede).
- **Endereço nos convites**: o endereço que os convidados usam para chegar a
  você, quando não é o seu primeiro endereço local (um endereço de VPN ou do
  Tailscale, por exemplo).
- **Etiquetas de nome** e **Texto novo dos outros**: por quanto tempo um nome
  fica acima do cursor de alguém depois que a pessoa o move, e por quanto tempo
  o que ela digitou fica tingido.

## Limites

- A sessão termina quando o anfitrião sai; não há como passar o papel de
  anfitrião adiante.
- Só um projeto no próprio computador do anfitrião pode ser compartilhado, não
  um aberto por SFTP.
- Um arquivo cujo texto ocupa mais de 16 MB não é compartilhado. Um arquivo
  compartilhado que cresce além do que uma mensagem consegue levar (32 MB, por
  exemplo depois de uma colagem enorme do lado do anfitrião) encerra as cópias
  dele dos convidados.
- Os convidados não podem iniciar os builds, os testes, as sessões de depuração
  nem os terminais do anfitrião.
- Admitir um **editor** significa confiar a ele código que roda na sua máquina,
  como você faria com alguém que pode fazer push no seu repositório: ele pode
  alterar qualquer arquivo-fonte compartilhado, e o que ele altera roda quando
  você compila, testa ou executa. Os arquivos de configuração de build e de
  execução precisam que você os salve (acima), mas verifique o que um editor
  alterou antes de executar qualquer coisa. Admita como observadores as pessoas
  em quem você não confia a esse ponto.

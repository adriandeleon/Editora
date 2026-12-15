---
title: Atividade
description: "A aba Atividade: o que o Editora está executando e quanto custa — a própria memória e CPU, os programas que ele iniciou, o trabalho em segundo plano e o tempo dos plugins — e como pará-los, reiniciá-los ou cancelá-los."
source: f0abc598c7d3
---

**`View: Activity`** (**Exibir: Atividade**, no menu **Ferramentas**, ao lado de
Doctor, e na paleta de comandos) abre uma aba que mostra o que o Editora está
executando agora e quanto custa cada parte. Clicar no indicador de atividade da
barra de status também a abre.

Use-a quando o Editora parecer lento, as ventoinhas dispararem ou um servidor de
linguagem parecer travado: ela diz se o custo é do próprio Editora, de um
servidor de linguagem reindexando, de um build, de um programa no terminal ou de
um plugin. O [Doctor](/docs/doctor) responde a outra pergunta — se as suas
ferramentas estão instaladas e configuradas.

A aba se atualiza a cada 2 segundos enquanto é a aba que você está olhando.
Quando está fechada, atrás de outra aba, ou com a janela minimizada, ela não mede
nada.

![A aba Atividade: cartões de CPU, Memória, Heap, atraso da thread da UI, coleta de lixo, threads e buffers no topo, os três primeiros sobre uma linha dos seus últimos dois minutos; os botões Parar, Reiniciar, Cancelar tarefa e Copiar relatório; a lista mostra Programas iniciados pelo Editora com o próprio Editora e o bash de um terminal, expandido até o sleep 600 que ele executa, cada um com seu ícone, PID, CPU, memória e tempo, com uma barra sob CPU e Memória; o painel Terminal embaixo executa sleep 600](/screenshots/docs/activity.png "Atividade com um terminal aberto: o bash conta o sleep que iniciou, e se expande para mostrá-lo.")

## Os números no topo

Cada número é um cartão. **CPU**, **Memória** e **Atraso da thread da UI**
desenham os seus últimos dois minutos ao lado do número, para que uma subida ou
um pico apareça num relance; **Heap** mostra uma barra de quão cheio ele está.

- **CPU** — o quanto o Editora está ocupado, como porcentagem de um núcleo
  (200 % significa o equivalente a dois núcleos).
- **Memória** — toda a memória que o processo do Editora ocupa (o heap, mais o
  runtime Java, o pipeline gráfico e as bibliotecas nativas).
- **Heap** — a memória que o código Java do Editora está usando, em relação ao
  máximo que ele pode usar.
- **Atraso da thread da UI** — o quanto a interface demora para responder, com
  o pior atraso dos últimos 10 segundos embaixo. Alguns milissegundos é normal;
  um atraso que você consegue sentir aparece aqui como centenas. **Copiar
  relatório** também informa o mais longo desde que a aba foi aberta.
- **Coleta de lixo** — o tempo gasto liberando memória no último minuto.
  Segundos aqui geralmente significam que o heap está quase cheio.
- **Threads** e **Buffers** — o número de threads e a memória fora do heap (o
  índice de pesquisa é lido do disco dessa forma).

Um cartão fica âmbar quando vale a pena olhar o seu número e vermelho quando ele
é um problema: um atraso da thread da UI de 100 ms (vermelho em meio segundo)
nos últimos 10 segundos, um heap 85 % cheio (vermelho em 95 %) ou um segundo de
coleta de lixo no último minuto (vermelho em cinco).

## Sua atenção nesta semana

Depois que você usa o ADE, uma fileira de cartões sob os números conta quanto
da sua atenção as sessões dele tomaram nesta semana, com o número da semana
passada sob cada um:

- **Perguntaram a você** — quantas vezes uma sessão parou para perguntar algo a
  você: uma permissão, uma pergunta ou um plano para aprovar.
- **Esperaram por você** — quanto tempo as sessões esperaram por essas
  respostas, somado.
- **Turnos interrompidos** e **Rebobinagens** — os turnos que você interrompeu
  enquanto rodavam e as vezes que você rebobinou uma sessão até um prompt
  anterior.
- **Não verificados** — turnos que alteraram código e não executaram nenhuma
  verificação depois.
- **Pareciam travados** — turnos que ficaram andando em círculos.

Menos é melhor: o mesmo trabalho pedindo menos de você. As contagens ficam
apenas neste computador, um pequeno arquivo por semana na pasta `attention` da
pasta de configurações do Editora, e nada é enviado a lugar nenhum. Arquivos com
mais de 26 semanas são removidos.

## A lista

**Programas iniciados pelo Editora** lista o próprio Editora e cada programa que
ele executa: servidores de linguagem, adaptadores de depuração, shells de
terminal, configurações de execução, builds, agentes e monitores de arquivos.
Cada linha mostra que tipo de programa é e a pasta do seu projeto, com CPU,
memória e há quanto tempo está rodando. Um ícone diz que tipo de programa é cada
linha, e uma barra sob CPU e Memória mostra quais linhas custam mais. Uma linha
conta os programas que ele, por
sua vez, iniciou (o jdtls, por exemplo, é um script que inicia o Java);
expanda-a para vê-los.

**Não rastreados pelo Editora** só aparece quando o Editora tem um processo filho
que ele não iniciou pelo seu registro de processos. Esses não são parados quando
o Editora fecha. Se algum continuar listado, por favor informe-o com **Copiar
relatório**.

**Em outras máquinas** lista programas rodando por SSH, em um contêiner ou no WSL.
Eles não têm números de CPU nem de memória.

**Trabalho em segundo plano** lista o que cada janela está fazendo em segundo
plano — uma pesquisa, uma instalação, uma lista de tarefas do Gradle — com há
quanto tempo está rodando.

**Plugins** lista cada plugin em execução com o número de chamadas dele que o
Editora mediu, a mais lenta, o tempo total e as falhas, se houver. Os plugins
compartilham a memória do Editora, então só o tempo deles pode ser mostrado, não
a memória. A medição começa na primeira vez que você abre a aba.

## Agir sobre uma linha

Selecione uma linha e use os botões acima da lista, o menu do botão direito dela
ou a paleta de comandos:

| Ação | Comando | Funciona em |
| --- | --- | --- |
| **Parar** | `activity.stopSelected` | Um programa iniciado pelo Editora, junto com os programas que ele iniciou. Terminais, execuções, builds e agentes perguntam antes, porque pará-los pode perder trabalho. |
| **Reiniciar** | `activity.restartSelected` | Um servidor de linguagem. |
| **Cancelar tarefa** | `activity.cancelSelected` | Trabalho em segundo plano que pode ser cancelado. |
| **Copiar linha de comando** | `activity.copyCommandLine` | Qualquer processo. |
| **Copiar relatório** | `activity.copyReport` | A aba inteira, como texto para um relatório de bug. |

![A pergunta Parar sobre a aba Atividade, com o bash selecionado: Parar “bash” e os programas que ele iniciou? Tudo o que ele não salvou será perdido. Cancelar e um botão vermelho Parar](/screenshots/docs/activity-stop.png "Parar em um terminal pergunta antes; Cancelar o deixa rodando.")

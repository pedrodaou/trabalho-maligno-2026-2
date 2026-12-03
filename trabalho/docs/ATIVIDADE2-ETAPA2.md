# Atividade 2 — entrega final (29/11/2026)

## O que foi concluido

Esta etapa completa o cliente da [primeira entrega](ATIVIDADE2-ETAPA1.md).
O cliente recebe varios pares de host e porta, conecta-se aos servidores,
consulta suas capacidades, divide o vetor proporcionalmente e envia as partes
para ordenacao. Depois coordena rodadas de mergeamento nos servidores ate
obter um unico vetor. O cliente nao ordena nem intercala localmente.

Os servidores conservam a ordenacao paralela da atividade 1, as classes
`AceitadoraDeConexao` e `SupervisoraDeConexao`, a espera com `join()`, uma unica
sessao ativa por vez e o comando de encerramento `DESATIVAR`.

## Compilar e executar

Requisitos: JDK 17 ou superior; Maven para a suite JUnit; Python 3.9 ou superior
para os scripts E2E. Cada servidor precisa enxergar pelo menos duas CPUs.

A partir da pasta `trabalho`:

```bash
mvn clean verify
```

Em cada maquina servidora, abra um terminal e execute, escolhendo sua porta:

```bash
java -cp target/classes br.edu.grupo10.app.ProgramaServidor 5000
```

Na maquina cliente, informe os IPs e as portas reais, por exemplo:

```bash
java -cp target/classes br.edu.grupo10.app.ProgramaCliente 192.168.1.10 5000 192.168.1.11 5000 192.168.1.12 5000
```

O programa pede tamanho e preenchimento manual ou aleatorio. Depois mostra a
capacidade e a quantidade de elementos destinada a cada servidor, ordena pela
rede e oferece impressao total, por intervalo ou nenhuma impressao.

Tambem e possivel usar um unico servidor ou varios processos na mesma maquina,
com portas distintas. Pares incompletos, portas invalidas e destinos duplicados
sao rejeitados. O formato de pares separados tambem permite hosts IPv6.

Para executar o JAR do pacote, substitua `target/classes` por
`bin/trabalho-maligno-1.0-SNAPSHOT.jar` nos comandos acima.

## Capacidade e divisao proporcional

A nova mensagem `ConsultarCapacidade` recebe `Capacidade(threadsOrdenadoras)`.
O valor vem do proprio ordenador do servidor: CPUs disponiveis para a JVM menos
uma, preservando a regra da atividade 1. Essa quantidade de workers e a medida
adotada de capacidade computacional. Ela nao mede frequencia de CPU, carga
momentanea, velocidade da rede ou memoria disponivel.

Para tamanho N e capacidades c, cada quota inicial e `floor(N * c / soma(c))`.
Os elementos restantes sao destinados as maiores partes fracionarias; empates
seguem a ordem canonica dos enderecos. O calculo usa `long` para produtos e somas.
Assim, nao ha perda, sobreposicao ou transbordamento nos limites de `int`.

| Capacidade | Parte de um vetor com 70 elementos |
|---:|---:|
| 1 | 10 |
| 2 | 20 |
| 4 | 40 |

Vetores menores que o numero de servidores podem gerar partes vazias. Essas
partes nao provocam pedidos de ordenacao nem merges desnecessarios.

## Ordenacao e mergeamento

1. O cliente resolve e verifica os destinos antes de abrir sessoes. Adquire as
   conexoes em ordem canonica de IP e porta; clientes com a mesma lista em
   ordens diferentes nao reservam os mesmos servidores em ordens opostas.
2. Consulta as capacidades e calcula os intervalos contiguos da entrada.
3. Envia todos os pedidos `Ordenar` antes de aguardar as confirmacoes, permitindo
   que cada maquina ordene sua parte simultaneamente com seu Merge Sort paralelo.
4. Recebe `OrdenacaoPronta` e busca cada `Resultado`.
5. Agrupa as partes ordenadas em pares. Envia os pedidos `Mergear` da rodada a
   sessoes distintas antes de esperar por `MergeamentoPronto` e pelos resultados.
   Uma parte sem par avanca para a proxima rodada.
6. Repete ate restar um vetor. Confere tamanho, ordem crescente e frequencia de
   todos os 256 valores de `byte`, preservando negativos, repetidos e extremos.

O envio e a recepcao sao coordenados por uma thread do cliente. O processamento
ocorre nos servidores independentes; nao sao necessarias threads de rede no cliente.
Durante cada rodada, cada sessao recebe no maximo uma operacao pendente.

As classes principais sao `ClienteDistribuido` (coordenacao), `Cliente`
(sessao/protocolo), `Endereco` (argumentos) e `Particionamento` (quotas).
As novas mensagens mantem a heranca de `Comunicado` e passam pelo filtro de
desserializacao existente. Os clientes da primeira etapa que usam somente
ordenacao continuam aceitos pelo servidor atualizado.

## Falhas e limites

Uma falha de conexao, protocolo, ordenacao, mergeamento ou verificacao do
resultado aborta a operacao distribuida e fecha todas as sessoes abertas.
O programa termina com codigo 1 e nao anuncia sucesso nem apresenta um vetor
parcial como resposta. Uma conexao fechada permite ao servidor atender o proximo
cliente depois que sua supervisora terminar.

O cliente preserva a entrada recebida e pode realizar varias ordenacoes na mesma
sessao pela API. Depois de uma falha distribuida, e necessario criar um novo cliente.
O fechamento normal envia `Encerrar` a cada servidor.

`DESATIVAR` fecha a escuta e a conexao ativa, interrompe a operacao local e aguarda
todas as threads; EOF na console tambem encerra o servidor. As regras anteriores
de 200.000.000 elementos por vetor/resultado, 5 segundos para conectar e 120
segundos por leitura estao em vigor. O limite de elementos foi ampliado em
03/12/2026; na entrega de 29/11 era de 16.000.000. Nao ha redistribuicao automatica apos falha.
Se o cliente cair durante um processamento, a operacao local pode terminar antes
de a supervisora detectar a conexao fechada; ela nao deixa uma sessao abandonada.

Para executar 200 milhoes de elementos, reserve heap para os vetores, copias e
buffers: use `java -Xmx3g` tanto no cliente quanto em cada servidor. O vetor
original ocupa cerca de 191 MiB, mas a operacao usa varias copias simultaneas.
Na demonstracao local com tres servidores, e preciso memoria disponivel para
as quatro JVMs; `-Xmx3g` e o teto de cada uma, nao uma reserva inicial integral.
Escolha preenchimento aleatorio (`2`) e nao imprima o vetor inteiro (`3`), ou
imprima apenas um intervalo (`2`). Reinicie os processos depois de atualizar o JAR.

## Testes e evidencias

```bash
mvn verify
python3 scripts/testar_distribuido.py
python3 scripts/testar_multisservidor.py
```

Os scripts usam Java local ou, quando ausente, Docker com a imagem
`eclipse-temurin:21-jdk` e rede do host no Linux. Cada processo usa uma porta
dinamica e os scripts verificam saidas e codigos de retorno.

| Verificacao | Resultado |
|---|---|
| JUnit: algoritmos, entrada, protocolo e integracao TCP | 49 testes, nenhuma falha ou omissao |
| E2E da primeira entrega | 20 verificacoes aprovadas |
| E2E multisservidor | 29 verificacoes aprovadas |
| Validacao de console anterior e benchmark | 13 cenarios aprovados |
| `test_all.sh` da raiz | Sete cenarios executados com sucesso |

A suite inclui mil cenarios reproduziveis de quotas, limites de inteiros,
capacidades 1:2:4, um vetor de um milhao de elementos, mais servidores que
elementos, contagem impar de partes, multiplas operacoes, clientes concorrentes
com destinos em ordens opostas, mensagens e resultados corrompidos, timeout,
servidor indisponivel, quedas durante ordenacao/mergeamento e `DESATIVAR`
durante operacao distribuida. Testes com barreiras comprovam o envio de todas
as ordenacoes e dos merges de uma rodada antes da espera pela primeira resposta.

Os E2E foram executados com JVMs distintas no mesmo host, incluindo simulacao
de CPUs diferentes com `-XX:ActiveProcessorCount`. A execucao em maquinas
fisicas distintas depende dos IPs acessiveis da rede da equipe.

Nesta sessao, JDK 21 e Maven 3.9.9 foram extraidos da imagem Docker ja existente
e executados no host. O Maven usou `-Djava.net.preferIPv6Addresses=true` porque
a rede IPv4 externa estava indisponivel. O compilador gerou bytecode Java 17.
Os testes legados rodaram em copia temporaria para preservar as evidencias antigas.

Registros: [JUnit/Maven](evidencias/atividade2-etapa2-maven.txt),
[E2E anterior](evidencias/atividade2-etapa2-e2e-regressao.txt),
[E2E multisservidor](evidencias/atividade2-etapa2-e2e-multi.txt),
[regressao de console](evidencias/atividade2-etapa2-regressao.txt) e
[cenarios do script da raiz](evidencias/atividade2-etapa2-cenarios.txt).

## Demonstracao

1. Inicie tres servidores em terminais separados. Para simular capacidades
   distintas no mesmo host, use os comandos abaixo em portas diferentes:

   ```bash
   java -XX:ActiveProcessorCount=2 -cp target/classes br.edu.grupo10.app.ProgramaServidor 5000
   java -XX:ActiveProcessorCount=3 -cp target/classes br.edu.grupo10.app.ProgramaServidor 5001
   java -XX:ActiveProcessorCount=5 -cp target/classes br.edu.grupo10.app.ProgramaServidor 5002
   ```

2. Execute o cliente com os tres pares de `127.0.0.1` e portas, escolha 70
   elementos aleatorios e mostre a distribuicao 10/20/40.
3. Repita com os sete valores `38, 27, 43, 3, 9, 82, 10` preenchidos manualmente.
   O resultado deve ser `[3, 9, 10, 27, 38, 43, 82]`.
4. Execute outro cliente para demonstrar o reaproveitamento dos servidores.
5. Digite `DESATIVAR` em cada servidor e mostre o encerramento.

Para gerar o pacote completo com fontes rastreados, evidencias, JAR e manifesto:

```bash
python3 scripts/empacotar_entrega.py
```

O arquivo resultante e `dist/trabalho-maligno-2026-2.zip` dentro de `trabalho`.
O envio a plataforma da disciplina e a demonstracao presencial continuam sendo
acoes da equipe.

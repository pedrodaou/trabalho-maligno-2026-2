# Atividade 2 — primeira entrega (26/11/2026)

Registro historico da primeira entrega. A implementacao final e os testes de
29/11 estao na [documentacao da segunda etapa](ATIVIDADE2-ETAPA2.md).

## Escopo desta entrega

O enunciado pede que o progresso da aula seja entregue no mesmo dia e que o
restante seja concluido ate domingo. Como nao determina quais funcionalidades
pertencem a cada prazo, esta entrega estabelece uma primeira etapa funcional:
servidor de ordenacao e mergeamento, protocolo de comunicacao e um cliente
inicial que usa um unico servidor. A segunda etapa ainda precisa ser implementada.

| Requisito | Situacao nesta etapa |
|---|---|
| Reaproveitar a ordenacao paralela da atividade 1 | Implementado sem alterar o algoritmo |
| Perguntar tamanho e preenchimento no cliente | Implementado em `ProgramaCliente` |
| Receber um vetor pela rede e ordenar no servidor | Implementado |
| Usar os processadores locais em paralelo | Mantida a regra de `availableProcessors() - 1` ordenadoras |
| Main iniciar `AceitadoraDeConexao` e aguardar `DESATIVAR` | Implementado |
| Aceitadora iniciar `SupervisoraDeConexao` e usar `join()` | Implementado |
| Mensagens que herdam de `Comunicado` | Implementado |
| Ordenacao pronta, mergeamento pronto e busca de resultado | Implementado |
| Resultado contendo somente o vetor | Implementado |
| Uma sessao ativa por servidor, seguida de outros clientes | Implementado |
| Endereco e porta nos argumentos do cliente | Implementado para um servidor |
| Conectar o cliente a varios servidores | Pendente para a etapa 2 |
| Consultar e comparar a capacidade dos servidores | Pendente para a etapa 2 |
| Dividir o vetor proporcionalmente a capacidade | Pendente para a etapa 2 |
| Distribuir partes e coordenar os merges pelo cliente | Pendente para a etapa 2 |
| Demonstrar o sistema completo entre varias maquinas | Pendente para a etapa 2 |

Os executaveis da atividade 1 continuam disponiveis para demonstracao e regressao.
O servidor novo nao solicita tamanho nem preenchimento de vetores.

## Executar

A partir da pasta `trabalho`, com JDK 17 ou superior e Maven:

```bash
mvn verify
```

Terminal 1:

```bash
java -cp target/classes br.edu.grupo10.app.ProgramaServidor 5000
```

Terminal 2:

```bash
java -cp target/classes br.edu.grupo10.app.ProgramaCliente 127.0.0.1 5000
```

O cliente pergunta tamanho e preenchimento, envia o vetor ao servidor e oferece
as mesmas opcoes de impressao da atividade 1. Para a entrada manual
`38, 27, 43, 3, 9, 82, 10`, a resposta e `[3, 9, 10, 27, 38, 43, 82]`.
Outra maquina pode usar o IP do servidor em lugar de `127.0.0.1`.

O servidor permanece em execucao depois que o cliente termina. Digite
`DESATIVAR` no terminal do servidor para fechar a escuta e a conexao ativa,
interromper uma operacao em andamento e aguardar todas as threads. EOF na
console tambem encerra o servidor. A JVM precisa enxergar ao menos duas CPUs,
conforme a atividade anterior.

Sem JDK/Maven local, compile com a imagem Docker usada na verificacao:

```bash
docker run --rm -v "$PWD":/app -w /app maven:3.9.9-eclipse-temurin-21 mvn -B -ntp verify
```

Para demonstrar com Docker, em dois terminais Linux:

```bash
docker run --rm -i --network host -v "$PWD":/app:ro -w /app eclipse-temurin:21-jdk java -cp target/classes br.edu.grupo10.app.ProgramaServidor 5000
docker run --rm -i --network host -v "$PWD":/app:ro -w /app eclipse-temurin:21-jdk java -cp target/classes br.edu.grupo10.app.ProgramaCliente 127.0.0.1 5000
```

## Protocolo da primeira etapa

Cada conexao usa `ObjectInputStream` e `ObjectOutputStream`. As mensagens sao
subclasses serializaveis de `Comunicado`. Ambos os lados enviam e descarregam o
cabecalho de saida antes de construir o leitor, evitando espera mutua.

| Cliente envia | Servidor responde |
|---|---|
| `Ordenar(vetor)` | `OrdenacaoPronta` |
| `Mergear(esquerda, direita)` | `MergeamentoPronto` |
| `BuscarResultado` | `Resultado(vetor)` |
| `Encerrar` | Fecha a sessao e permite atender o proximo cliente |
| Pedido invalido ou fora de sequencia | `Erro(mensagem)` |

Ha no maximo um resultado pendente por sessao. O cliente deve busca-lo antes
de iniciar outra operacao; a busca consome esse resultado. As partes de um
mergeamento precisam estar ordenadas. O mergeamento e linear e preserva
negativos, repetidos e limites de `byte`.

A aceitadora aguarda a supervisora com `join()`. Uma segunda conexao pode entrar
na fila TCP, mas nao recebe atendimento ate o fim da primeira sessao. O fechamento
abrupto ou um objeto fora do protocolo encerra somente a sessao correspondente.

O protocolo limita cada vetor e o resultado do mergeamento a 16.000.000 elementos.
O filtro de desserializacao admite as classes de mensagens e `byte[]`, com limite
de profundidade. Os vetores sao copiados nas fronteiras das mensagens; o cache de
serializacao e reiniciado a cada envio. O cliente tem prazo de 5 segundos para
conectar e 120 segundos por leitura. Esses prazos incluem eventual espera na fila
do servidor; esta etapa nao oferece reconexao automatica.

## Verificacao

```bash
mvn verify
python3 scripts/testar_distribuido.py
```

O script E2E requer Python 3.9 ou superior. Usa Java local quando disponivel ou
Docker com `eclipse-temurin:21-jdk` e rede do host no Linux. Ele inicia JVMs
separadas para servidor e clientes, usa porta dinamica e valida saidas e codigos
de retorno. Uma falha encerra o script com codigo diferente de zero.

Foram executados:

- 26 testes JUnit, incluindo os 14 testes anteriores e 12 novos testes de
  mergeamento, mensagens e integracao TCP, sem falhas ou testes ignorados;
- 20 verificacoes E2E: preenchimento manual/aleatorio, limites, repetidos,
  validacao de entrada, opcoes de impressao, reconexao, EOF, argumentos invalidos,
  indisponibilidade, CPU unica e `DESATIVAR`;
- a validacao anterior de 13 cenarios de console e benchmark, em uma copia
  temporaria para preservar as evidencias da atividade 1;
- os sete cenarios do `test_all.sh` da raiz, incluindo vetor de um milhao de
  elementos, benchmark e limite de memoria, tambem em uma copia temporaria.

Os testes TCP tambem exercitam busca antes de uma operacao, preservacao do
resultado pendente, mergeamento invalido, mensagens inesperadas, objetos fora do
protocolo, vetores excessivos, queda abrupta, exclusao entre sessoes e cancelamento
durante ordenacao com verificacao de termino das threads.

Registros desta execucao: [Maven](evidencias/atividade2-etapa1-maven.txt),
[E2E](evidencias/atividade2-etapa1-e2e.txt) e
[regressao anterior](evidencias/atividade2-etapa1-regressao.txt), alem do
[test_all.sh](evidencias/atividade2-etapa1-cenarios.txt).

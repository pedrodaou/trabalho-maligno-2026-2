# Relatório de complementação — Atividade 2

**Disciplina:** Programação Paralela e Distribuída  
**Instituição:** PUC-Campinas — Escola Politécnica  
**Grupo:** 10  
**Primeira entrega:** 26/11/2026  
**Conclusão da implementação complementar:** 29/11/2026

## Situação na primeira entrega

Na versão entregue inicialmente, o programa da atividade anterior já havia sido
adaptado para funcionar como servidor TCP, mantendo o Merge Sort paralelo.
Também estavam implementados o protocolo com mensagens derivadas de
`Comunicado`, as threads `AceitadoraDeConexao` e `SupervisoraDeConexao`, a espera
com `join()`, o atendimento de um cliente por vez e o encerramento pelo comando
`DESATIVAR`.

O servidor já recebia pedidos de ordenação e mergeamento, comunicava a conclusão
dessas operações e permitia buscar o vetor resultante. O cliente inicial já
perguntava o tamanho e o modo de preenchimento do vetor e conseguia solicitar
sua ordenação a um único servidor.

O que ainda faltava era coordenar vários servidores: identificar a capacidade
de cada um, distribuir o vetor proporcionalmente, solicitar as ordenações e
organizar os mergeamentos até obter o resultado completo.

## O que foi acrescentado após a primeira entrega

1. **Conexão com vários servidores.** O cliente passou a aceitar uma lista de
   pares de host e porta nos argumentos da execução. Foram acrescentadas a
   validação desses pares, a rejeição de destinos duplicados e a aquisição das
   conexões em uma ordem comum, evitando impasses entre clientes que informam
   os mesmos servidores em ordens diferentes.

2. **Consulta de capacidade e divisão proporcional.** Foram adicionadas as
   mensagens `ConsultarCapacidade` e `Capacidade`. Cada servidor informa sua
   quantidade de threads ordenadoras, correspondente aos processadores
   disponíveis para a JVM menos um. Esse valor foi adotado como medida de
   capacidade para calcular o tamanho das partes. Os restos da divisão são
   distribuídos sem perder nem repetir elementos. Por exemplo, capacidades
   1, 2 e 4 recebem, respectivamente, 10, 20 e 40 elementos de um vetor de 70.

3. **Coordenação da ordenação distribuída.** Foi criada a classe
   `ClienteDistribuido`, que envia as partes aos servidores antes de aguardar
   as respostas, permitindo o processamento simultâneo. Cada servidor continua
   usando o algoritmo paralelo da atividade anterior para ordenar sua parte.

4. **Coordenação dos mergeamentos remotos.** O cliente passou a reunir as partes
   ordenadas em pares e solicitar seu mergeamento aos servidores em rodadas.
   Uma parte sem par segue para a rodada seguinte. O processo termina quando
   resta um único vetor; a ordenação e a intercalação são realizadas nos
   servidores.

5. **Verificação do resultado e tratamento de falhas distribuídas.** Foram
   acrescentadas verificações do tamanho, da ordem crescente e da frequência
   dos valores do vetor final. Falhas de conexão, de protocolo ou de operação
   encerram as sessões abertas e impedem que um resultado parcial seja
   apresentado como uma execução bem-sucedida.

6. **Testes e documentação da entrega completa.** Foram adicionados testes para
   o particionamento, a coordenação entre servidores, a concorrência e as
   falhas de comunicação, além das instruções de execução e das evidências.

## Validação realizada

A versão final passou em **49 testes JUnit** e **49 verificações E2E**, sendo
20 da primeira etapa e 29 de execução multisservidor. Também foram executados
os 13 cenários de console da validação anterior, o benchmark e os sete cenários
do script `test_all.sh`.

Os testes incluíram capacidades diferentes, dois, três e cinco servidores,
vetor de um milhão de elementos, valores negativos e repetidos, partes sem par,
mais servidores que elementos, clientes concorrentes, respostas inválidas,
queda de conexão e desativação durante uma operação distribuída.

Os E2E utilizaram JVMs separadas no mesmo computador, com diferentes quantidades
de CPUs visíveis para simular capacidades distintas. Essa validação não
substitui a demonstração presencial em máquinas físicas diferentes.

## Identificação das versões e arquivos entregues

A primeira entrega está registrada no commit `4a27b69`, de 26/11/2026. As
implementações complementares estão no commit `6cc8fd8`, de 29/11/2026.
Este relatório descreve a diferença entre essas duas versões.

O pacote `trabalho-maligno-2026-2.zip` reúne o código completo, os testes, o JAR,
as instruções de execução, as evidências e este relatório. O detalhamento
técnico está em [ATIVIDADE2-ETAPA2.md](ATIVIDADE2-ETAPA2.md), com links para os
registros dos testes.

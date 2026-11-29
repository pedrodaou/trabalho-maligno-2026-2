# Checklist de entrega

## Atividade 2 — entrega final

- [x] Cliente com varios pares de host e porta nos argumentos.
- [x] Consulta de capacidade real das threads ordenadoras de cada servidor.
- [x] Particionamento proporcional e ordenacao simultanea nas maquinas servidoras.
- [x] Rodadas de mergeamento remoto ate restar um vetor.
- [x] Aceitadora e supervisora, `join()`, sessao exclusiva e comando `DESATIVAR`.
- [x] Validacao do resultado e encerramento das conexoes em caso de falha.
- [x] 49 testes JUnit e 49 verificacoes E2E (20 anteriores e 29 multisservidor).
- [x] Regressao dos 13 cenarios anteriores e dos sete cenarios do `test_all.sh`.

Instrucoes e registros: [segunda etapa](ATIVIDADE2-ETAPA2.md).
Os E2E usam JVMs separadas no mesmo host. A demonstracao presencial entre
maquinas diferentes e o envio ao ambiente da disciplina cabem a equipe.

## Atividade 1 — checklist original

## Incluido no projeto e no pacote

- [x] Codigo Java: MergeSort, ParallelMergeSort, ProgramaSequencial, ProgramaParalelo,
  Comparador, Teclado, ConsoleVetores, MaiorVetorAproximado e Benchmark.
- [x] Entrada manual/aleatoria, logs, impressao completa/parcial e medicao de tempo.
- [x] Ordenadoras em quantidade processadores - 1 e juntadoras em rodadas com join().
- [x] Tratamento de entradas invalidas, memoria insuficiente e interrupcoes.
- [x] Quatorze testes automatizados e treze cenarios de console validados.
- [x] Capturas das paginas de evidencia com saida real, HTMLs e logs originais.
- [x] Relato de testes com dez linhas.
- [x] Desempenho com ambiente, aquecimento, repeticoes, medianas e CSV.
- [x] Diario com os tres integrantes, distribuicao e impressoes sugeridas,
  cronologia verificavel e conclusao tecnica.
- [x] Roteiro de demonstracao e script de empacotamento com SHA-256.

## Acoes dependentes da equipe ou do ambiente externo

- [x] Revisar e confirmar as tarefas, janelas de trabalho e impressoes sugeridas
  no diario reconstruido para que correspondam a experiencia real da equipe.
- [ ] Se exigido pelo professor, fazer capturas do terminal na maquina da apresentacao.
- [ ] Enviar `dist/trabalho-maligno-2026-2.zip` ao Canvas e conferir o recebimento.
- [ ] Confirmar a escala e realizar a demonstracao presencial a partir de 06/10/2026.

Canvas e apresentacao presencial nao foram realizados por esta sessao.
Nao ha acesso autenticado ao Canvas disponivel no ambiente desta conversa.

## Conferencia do pacote

```bash
mvn clean test package
python3 scripts/empacotar_entrega.py
unzip -l dist/trabalho-maligno-2026-2.zip
```

O ZIP contem fontes, testes, scripts, documentos, evidencias, JAR em `bin/`
e `SHA256SUMS.txt`. A pasta `dist/` e ignorada pelo Git para evitar versionar
o ZIP gerado; fontes e evidencias ficam no repositorio.

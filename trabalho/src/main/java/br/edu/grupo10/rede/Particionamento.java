package br.edu.grupo10.rede;

import java.util.Arrays;
import java.util.Objects;

/** Distribuicao proporcional pelo metodo dos maiores restos, com desempate por indice. */
public final class Particionamento {
    private Particionamento() { }

    public static int[] calcular(int tamanho, int[] capacidades) {
        Objects.requireNonNull(capacidades, "Capacidades ausentes.");
        if (tamanho < 0 || capacidades.length == 0) {
            throw new IllegalArgumentException("Tamanho ou quantidade de servidores invalida.");
        }
        long soma = 0;
        for (int capacidade : capacidades) {
            if (capacidade < 1) throw new IllegalArgumentException("Capacidades devem ser positivas.");
            soma += capacidade;
        }
        int[] partes = new int[capacidades.length];
        long[] restos = new long[capacidades.length];
        Integer[] indices = new Integer[capacidades.length];
        int distribuidos = 0;
        for (int i = 0; i < capacidades.length; i++) {
            long produto = (long) tamanho * capacidades[i];
            partes[i] = (int) (produto / soma);
            restos[i] = produto % soma;
            indices[i] = i;
            distribuidos += partes[i];
        }
        Arrays.sort(indices, (a, b) -> {
            int comparacao = Long.compare(restos[b], restos[a]);
            return comparacao == 0 ? Integer.compare(a, b) : comparacao;
        });
        for (int i = 0; i < tamanho - distribuidos; i++) partes[indices[i]]++;
        return partes;
    }
}

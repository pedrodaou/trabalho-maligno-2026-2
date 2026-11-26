package br.edu.grupo10.rede;

import java.util.Objects;

/** Intercalacao linear de duas partes previamente ordenadas. */
public final class Operacoes {
    private Operacoes() { }

    public static byte[] mergear(byte[] esquerda, byte[] direita) throws InterruptedException {
        validarOrdenado(esquerda);
        validarOrdenado(direita);
        if ((long) esquerda.length + direita.length > Canal.LIMITE_ELEMENTOS) {
            throw new IllegalArgumentException("Resultado excede o limite de elementos.");
        }
        byte[] resultado = new byte[esquerda.length + direita.length];
        int i = 0, j = 0;
        for (int k = 0; k < resultado.length; k++) {
            verificarInterrupcao(k);
            resultado[k] = j == direita.length
                    || (i < esquerda.length && esquerda[i] <= direita[j])
                    ? esquerda[i++] : direita[j++];
        }
        return resultado;
    }

    private static void validarOrdenado(byte[] vetor) throws InterruptedException {
        Objects.requireNonNull(vetor, "Vetor ausente.");
        for (int i = 1; i < vetor.length; i++) {
            verificarInterrupcao(i);
            if (vetor[i - 1] > vetor[i]) {
                throw new IllegalArgumentException("Mergeamento requer partes ordenadas.");
            }
        }
        verificarInterrupcao(0);
    }

    private static void verificarInterrupcao(int indice) throws InterruptedException {
        if ((indice & 4095) == 0 && Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Mergeamento interrompido.");
        }
    }
}

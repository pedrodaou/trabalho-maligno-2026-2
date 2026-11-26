package br.edu.grupo10.rede;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class OperacoesTest {
    @Test
    void mergeCoincideComOrdenacaoDaConcatenacao() throws Exception {
        Random random = new Random(10);
        for (int tamanho : new int[]{0, 1, 7, 10_003}) {
            byte[] esquerda = new byte[tamanho];
            byte[] direita = new byte[tamanho / 2];
            random.nextBytes(esquerda);
            random.nextBytes(direita);
            Arrays.sort(esquerda);
            Arrays.sort(direita);
            byte[] copia = esquerda.clone();
            byte[] esperado = Arrays.copyOf(esquerda, esquerda.length + direita.length);
            System.arraycopy(direita, 0, esperado, esquerda.length, direita.length);
            Arrays.sort(esperado);
            assertArrayEquals(esperado, Operacoes.mergear(esquerda, direita));
            assertArrayEquals(copia, esquerda);
        }
        assertArrayEquals(new byte[]{-128, -1, -1, 0, 127},
                Operacoes.mergear(new byte[]{-128, -1, 127}, new byte[]{-1, 0}));
    }

    @Test
    void rejeitaPartesDesordenadasNulasEResultadoExcessivo() {
        assertThrows(IllegalArgumentException.class,
                () -> Operacoes.mergear(new byte[]{2, 1}, new byte[0]));
        assertThrows(IllegalArgumentException.class,
                () -> Operacoes.mergear(new byte[0], new byte[]{2, 1}));
        assertThrows(NullPointerException.class, () -> Operacoes.mergear(null, new byte[0]));
        assertThrows(IllegalArgumentException.class,
                () -> Operacoes.mergear(new byte[Canal.LIMITE_ELEMENTOS], new byte[1]));
    }

    @Test
    void respeitaInterrupcaoMesmoComPartesVazias() {
        try {
            Thread.currentThread().interrupt();
            assertThrows(InterruptedException.class,
                    () -> Operacoes.mergear(new byte[0], new byte[0]));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void mensagensProtegemVetoresContraMutacaoExterna() {
        byte[] entrada = {3, 1};
        Comunicado.Ordenar ordenar = new Comunicado.Ordenar(entrada);
        Comunicado.Mergear mergear = new Comunicado.Mergear(entrada, entrada);
        Comunicado.Resultado resultado = new Comunicado.Resultado(entrada);
        entrada[0] = 9;
        ordenar.vetor()[0] = 8;
        mergear.esquerda()[0] = 8;
        resultado.vetor()[0] = 8;
        assertArrayEquals(new byte[]{3, 1}, ordenar.vetor());
        assertArrayEquals(new byte[]{3, 1}, mergear.esquerda());
        assertArrayEquals(new byte[]{3, 1}, mergear.direita());
        assertArrayEquals(new byte[]{3, 1}, resultado.vetor());
        assertThrows(NullPointerException.class, () -> new Comunicado.Ordenar(null));
    }
}

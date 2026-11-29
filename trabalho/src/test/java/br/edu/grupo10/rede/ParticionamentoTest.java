package br.edu.grupo10.rede;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ParticionamentoTest {
    @Test
    void divideProporcionalmenteComRestosEDesempateEstavel() {
        assertArrayEquals(new int[]{10, 20, 40}, Particionamento.calcular(70, new int[]{1, 2, 4}));
        assertArrayEquals(new int[]{1, 3, 6}, Particionamento.calcular(10, new int[]{1, 2, 4}));
        assertArrayEquals(new int[]{3, 2, 2}, Particionamento.calcular(7, new int[]{1, 1, 1}));
        assertArrayEquals(new int[]{1, 0, 0}, Particionamento.calcular(1, new int[]{1, 1, 1}));
        assertArrayEquals(new int[]{0, 0, 1}, Particionamento.calcular(1, new int[]{1, 2, 4}));
        assertArrayEquals(new int[]{0, 0}, Particionamento.calcular(0, new int[]{2, 3}));
    }

    @Test
    void naoTransbordaComLimitesDeInteiros() {
        assertArrayEquals(new int[]{715827883, 715827882, 715827882},
                Particionamento.calcular(Integer.MAX_VALUE,
                        new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}));
        assertArrayEquals(new int[]{Integer.MAX_VALUE},
                Particionamento.calcular(Integer.MAX_VALUE, new int[]{Integer.MAX_VALUE}));
    }

    @Test
    void rejeitaParametrosInvalidos() {
        assertThrows(NullPointerException.class, () -> Particionamento.calcular(1, null));
        assertThrows(IllegalArgumentException.class, () -> Particionamento.calcular(-1, new int[]{1}));
        assertThrows(IllegalArgumentException.class, () -> Particionamento.calcular(1, new int[0]));
        assertThrows(IllegalArgumentException.class, () -> Particionamento.calcular(1, new int[]{0}));
        assertThrows(IllegalArgumentException.class, () -> Particionamento.calcular(1, new int[]{1, -2}));
    }

    @Test
    void preservaSomaECadaQuotaEmMilCenarios() {
        Random random = new Random(29);
        for (int rodada = 0; rodada < 1000; rodada++) {
            int[] capacidades = random.ints(1 + random.nextInt(30), 1, Integer.MAX_VALUE).toArray();
            int[] copia = capacidades.clone();
            int tamanho = random.nextInt(Integer.MAX_VALUE);
            int[] partes = Particionamento.calcular(tamanho, capacidades);
            assertEquals(tamanho, Arrays.stream(partes).asLongStream().sum());
            long soma = Arrays.stream(capacidades).asLongStream().sum();
            for (int i = 0; i < partes.length; i++) {
                long piso = (long) tamanho * capacidades[i] / soma;
                assertTrue(partes[i] == piso || partes[i] == piso + 1);
            }
            assertArrayEquals(copia, capacidades);
        }
    }

    @Test
    void validaTodosOsParesDeArgumentos() {
        var enderecos = Endereco.dosArgumentos(new String[]{"  localhost ", "1", "::1", "65535"});
        assertEquals(new Endereco("localhost", 1), enderecos.get(0));
        assertEquals(new Endereco("::1", 65535), enderecos.get(1));
        assertThrows(UnsupportedOperationException.class, () -> enderecos.clear());
        assertThrows(IllegalArgumentException.class, () -> Endereco.dosArgumentos(new String[0]));
        assertThrows(IllegalArgumentException.class, () -> Endereco.dosArgumentos(new String[]{"host"}));
        assertThrows(NumberFormatException.class, () -> Endereco.dosArgumentos(new String[]{"host", "abc"}));
        assertThrows(IllegalArgumentException.class, () -> new Endereco(" ", 1));
        assertThrows(IllegalArgumentException.class, () -> new Endereco("host", 0));
        assertThrows(IllegalArgumentException.class, () -> new Endereco("host", 65536));
        assertThrows(NullPointerException.class, () -> new Endereco(null, 1));
        assertThrows(IllegalArgumentException.class, () -> new Comunicado.Capacidade(0));
    }
}

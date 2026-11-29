package br.edu.grupo10.rede;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(30)
class ClienteDistribuidoTest {
    @Test
    void distribuiProporcionalmenteEExecutaMergesRemotos() throws Exception {
        try (ServidorSimulado a = new ServidorSimulado(1);
             ServidorSimulado b = new ServidorSimulado(2);
             ServidorSimulado c = new ServidorSimulado(4);
             ClienteDistribuido cliente = new ClienteDistribuido(List.of(a.endereco(), b.endereco(), c.endereco()))) {
            byte[] entrada = new byte[70];
            new Random(29).nextBytes(entrada);
            byte[] copia = entrada.clone();
            byte[] esperado = entrada.clone();
            Arrays.sort(esperado);
            assertArrayEquals(esperado, cliente.ordenar(entrada));
            assertArrayEquals(copia, entrada);
            assertEquals(10, a.ordenacoes.get(0).length);
            assertEquals(20, b.ordenacoes.get(0).length);
            assertEquals(40, c.ordenacoes.get(0).length);
            assertEquals(2, a.merges.size() + b.merges.size() + c.merges.size());
            int[] capacidades = cliente.capacidades();
            capacidades[0] = 999;
            assertFalse(Arrays.equals(capacidades, cliente.capacidades()));
            assertThrows(UnsupportedOperationException.class, () -> cliente.destinos().clear());
        }
    }

    @Test
    void enviaOrdenacoesEMergesDaRodadaSemEsperarRespostaDoPrimeiro() throws Exception {
        List<ServidorSimulado> servidores = new ArrayList<>();
        CountDownLatch ordenacoes = new CountDownLatch(4);
        CountDownLatch merges = new CountDownLatch(2);
        AtomicInteger quantidadeMerges = new AtomicInteger();
        try {
            for (int i = 0; i < 4; i++) {
                ServidorSimulado servidor = new ServidorSimulado(1);
                servidores.add(servidor);
                servidor.antesOrdenar = () -> {
                    ordenacoes.countDown();
                    assertTrue(ordenacoes.await(5, TimeUnit.SECONDS), "Ordenacoes nao foram enviadas em paralelo.");
                };
                servidor.antesMergear = () -> {
                    if (quantidadeMerges.incrementAndGet() <= 2) {
                        merges.countDown();
                        assertTrue(merges.await(5, TimeUnit.SECONDS), "Merges da rodada foram serializados.");
                    }
                };
            }
            try (ClienteDistribuido cliente = new ClienteDistribuido(
                    servidores.stream().map(ServidorSimulado::endereco).toList())) {
                assertArrayEquals(new byte[]{-128, -1, 0, 1, 2, 3, 3, 127},
                        cliente.ordenar(new byte[]{3, 127, -1, 0, -128, 1, 3, 2}));
                assertEquals(3, quantidadeMerges.get());
            }
        } finally {
            for (ServidorSimulado servidor : servidores) servidor.close();
        }
    }

    @Test
    void funcionaComUmDoisTresECincoServidoresReais() throws Exception {
        for (int quantidade : new int[]{1, 2, 3, 5}) {
            List<Servidor> servidores = new ArrayList<>();
            try {
                for (int i = 0; i < quantidade; i++) {
                    Servidor servidor = new Servidor(0);
                    servidores.add(servidor);
                    servidor.iniciar();
                }
                List<Endereco> enderecos = servidores.stream()
                        .map(s -> new Endereco("127.0.0.1", s.porta())).toList();
                try (ClienteDistribuido cliente = new ClienteDistribuido(enderecos)) {
                    for (int tamanho : new int[]{0, 1, 2, 7, 100_003}) {
                        byte[] entrada = new byte[tamanho];
                        new Random(tamanho).nextBytes(entrada);
                        byte[] esperado = entrada.clone();
                        Arrays.sort(esperado);
                        assertArrayEquals(esperado, cliente.ordenar(entrada));
                    }
                }
            } finally {
                for (Servidor servidor : servidores) servidor.close();
            }
        }
    }

    @Test
    void evitaPedidosVaziosQuandoHaMaisServidoresQueElementos() throws Exception {
        try (ServidorSimulado a = new ServidorSimulado(1);
             ServidorSimulado b = new ServidorSimulado(2);
             ServidorSimulado c = new ServidorSimulado(4);
             ClienteDistribuido cliente = new ClienteDistribuido(List.of(a.endereco(), b.endereco(), c.endereco()))) {
            assertArrayEquals(new byte[0], cliente.ordenar(new byte[0]));
            assertArrayEquals(new byte[]{-128}, cliente.ordenar(new byte[]{-128}));
            assertEquals(0, a.ordenacoes.size());
            assertEquals(0, b.ordenacoes.size());
            assertEquals(1, c.ordenacoes.size());
            assertEquals(0, a.merges.size() + b.merges.size() + c.merges.size());
        }
    }

    @Test
    void rejeitaDestinosInvalidosEDuplicatasInclusiveAliases() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> new ClienteDistribuido(List.of()));
        assertThrows(NullPointerException.class, () -> new ClienteDistribuido(null));
        try (ServidorSimulado servidor = new ServidorSimulado(1)) {
            Endereco endereco = servidor.endereco();
            assertThrows(IllegalArgumentException.class,
                    () -> new ClienteDistribuido(List.of(endereco, endereco)));
            assertThrows(IllegalArgumentException.class, () -> new ClienteDistribuido(List.of(endereco,
                    new Endereco("127.000.000.001", endereco.porta()))));
            assertTrue(servidor.ordenacoes.isEmpty());
        }
    }

    @Test
    void falhaAoConsultarCapacidadeLiberaConexoesJaAbertas() throws Exception {
        try (ServidorSimulado a = new ServidorSimulado(1); ServidorSimulado b = new ServidorSimulado(1)) {
            ServidorSimulado primeiro = a.endereco().porta() < b.endereco().porta() ? a : b;
            ServidorSimulado segundo = primeiro == a ? b : a;
            segundo.alterarResposta = resposta -> new Comunicado.Erro("capacidade indisponivel");
            assertThrows(IOException.class,
                    () -> new ClienteDistribuido(List.of(a.endereco(), b.endereco())));
            try (Cliente cliente = new Cliente("127.0.0.1", primeiro.endereco().porta(), 1_000)) {
                assertEquals(1, cliente.capacidade());
            }
        }
    }

    @Test
    void erroDeOrdenacaoAbortaTodasAsSessoes() throws Exception {
        try (ServidorSimulado a = new ServidorSimulado(1); ServidorSimulado b = new ServidorSimulado(1)) {
            a.alterarResposta = resposta -> resposta instanceof Comunicado.OrdenacaoPronta
                    ? new Comunicado.Erro("ordenacao recusada") : resposta;
            try (ClienteDistribuido cliente = new ClienteDistribuido(List.of(a.endereco(), b.endereco()))) {
                IOException erro = assertThrows(IOException.class, () -> cliente.ordenar(new byte[]{3, 2, 1, 0}));
                assertTrue(erro.getMessage().contains("recusada"));
                assertThrows(IllegalStateException.class, () -> cliente.ordenar(new byte[0]));
            }
            for (ServidorSimulado servidor : List.of(a, b)) {
                try (Cliente novo = new Cliente("127.0.0.1", servidor.endereco().porta(), 1_000)) {
                    assertEquals(1, novo.capacidade());
                }
            }
        }
    }

    @Test
    void erroDeMergeAbortaSemRetornarVetorParcial() throws Exception {
        try (ServidorSimulado a = new ServidorSimulado(1); ServidorSimulado b = new ServidorSimulado(1)) {
            a.alterarResposta = b.alterarResposta = resposta -> resposta instanceof Comunicado.MergeamentoPronto
                    ? new Comunicado.Erro("merge recusado") : resposta;
            try (ClienteDistribuido cliente = new ClienteDistribuido(List.of(a.endereco(), b.endereco()))) {
                assertThrows(IOException.class, () -> cliente.ordenar(new byte[]{2, 1}));
            }
        }
    }

    @Test
    void quedaDuranteOrdenacaoOuMergeLiberaDemaisSessoes() throws Exception {
        for (boolean duranteMerge : new boolean[]{false, true}) {
            try (ServidorSimulado a = new ServidorSimulado(1); ServidorSimulado b = new ServidorSimulado(1)) {
                if (duranteMerge) {
                    a.antesMergear = a::derrubarConexao;
                    b.antesMergear = b::derrubarConexao;
                } else {
                    a.antesOrdenar = a::derrubarConexao;
                }
                try (ClienteDistribuido cliente = new ClienteDistribuido(List.of(a.endereco(), b.endereco()))) {
                    assertThrows(IOException.class, () -> cliente.ordenar(new byte[]{3, 2, 1, 0}));
                }
                for (ServidorSimulado servidor : List.of(a, b)) {
                    try (Cliente novo = new Cliente("127.0.0.1", servidor.endereco().porta(), 1_000)) {
                        assertEquals(1, novo.capacidade());
                    }
                }
            }
        }
    }

    @Test
    void detectaTamanhoOrdemEElementosCorrompidosNaResposta() throws Exception {
        for (byte[] corrompido : new byte[][]{{1}, {2, 1}, {1, 1}}) {
            try (ServidorSimulado servidor = new ServidorSimulado(1)) {
                servidor.alterarResposta = resposta -> resposta instanceof Comunicado.Resultado
                        ? new Comunicado.Resultado(corrompido) : resposta;
                try (ClienteDistribuido cliente = new ClienteDistribuido(List.of(servidor.endereco()))) {
                    assertThrows(IOException.class, () -> cliente.ordenar(new byte[]{2, 1}));
                }
            }
        }
    }

    @Test
    void validaEntradaEPermiteFecharMaisDeUmaVez() throws Exception {
        try (ServidorSimulado servidor = new ServidorSimulado(1)) {
            ClienteDistribuido cliente = new ClienteDistribuido(List.of(servidor.endereco()));
            try {
                assertThrows(NullPointerException.class, () -> cliente.ordenar(null));
                assertThrows(IllegalArgumentException.class,
                        () -> cliente.ordenar(new byte[Canal.LIMITE_ELEMENTOS + 1]));
                assertArrayEquals(new byte[]{1}, cliente.ordenar(new byte[]{1}));
            } finally { cliente.close(); }
            cliente.close();
            assertThrows(IllegalStateException.class, () -> cliente.ordenar(new byte[]{1}));
        }
    }
}

package br.edu.grupo10.rede;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(15)
class ClienteTest {
    @Test
    void consultaCapacidadeEIntercalaPeloServidorReal() throws Exception {
        try (Servidor servidor = new Servidor(0)) {
            servidor.iniciar();
            try (Cliente cliente = new Cliente("127.0.0.1", servidor.porta())) {
                assertEquals(Runtime.getRuntime().availableProcessors() - 1, cliente.capacidade());
                assertArrayEquals(new byte[]{-128, -1, 0, 3, 3, 127},
                        cliente.mergear(new byte[]{-128, 0, 3}, new byte[]{-1, 3, 127}));
                assertThrows(IOException.class, () -> cliente.mergear(new byte[]{2, 1}, new byte[0]));
                assertArrayEquals(new byte[]{1, 2}, cliente.ordenar(new byte[]{2, 1}));
            }
        }
    }

    @Test
    void rejeitaSobreposicaoDePedidosEBuscaSemPedido() throws Exception {
        try (ServidorSimulado servidor = new ServidorSimulado(2);
             Cliente cliente = new Cliente("127.0.0.1", servidor.endereco().porta())) {
            assertThrows(IllegalStateException.class, cliente::receberResultado);
            cliente.solicitarOrdenacao(new byte[]{2, 1});
            assertThrows(IllegalStateException.class, cliente::capacidade);
            assertThrows(IllegalStateException.class, () -> cliente.ordenar(new byte[]{1}));
            assertThrows(IllegalStateException.class, () -> cliente.mergear(new byte[0], new byte[0]));
            assertArrayEquals(new byte[]{1, 2}, cliente.receberResultado());
            assertEquals(2, cliente.capacidade());
        }
    }

    @Test
    void rejeitaConfirmacaoETipoDeResultadoInesperados() throws Exception {
        for (boolean naConfirmacao : new boolean[]{true, false}) {
            try (ServidorSimulado servidor = new ServidorSimulado(1)) {
                servidor.alterarResposta = resposta ->
                        (naConfirmacao && resposta instanceof Comunicado.OrdenacaoPronta)
                        || (!naConfirmacao && resposta instanceof Comunicado.Resultado)
                                ? new Comunicado.Capacidade(1) : resposta;
                try (Cliente cliente = new Cliente("127.0.0.1", servidor.endereco().porta())) {
                    assertThrows(IOException.class, () -> cliente.ordenar(new byte[]{2, 1}));
                }
            }
        }
    }

    @Test
    void rejeitaTipoDeCapacidadeInesperado() throws Exception {
        try (ServidorSimulado servidor = new ServidorSimulado(1)) {
            servidor.alterarResposta = resposta -> new Comunicado.OrdenacaoPronta();
            try (Cliente cliente = new Cliente("127.0.0.1", servidor.endereco().porta())) {
                assertThrows(IOException.class, cliente::capacidade);
            }
        }
    }

    @Test
    void limiteDeLeituraEncerraEsperaSemResposta() throws Exception {
        try (ServidorSimulado servidor = new ServidorSimulado(1)) {
            servidor.antesOrdenar = () -> new CountDownLatch(1).await();
            Cliente cliente = new Cliente("127.0.0.1", servidor.endereco().porta(), 100);
            try {
                assertThrows(SocketTimeoutException.class, () -> cliente.ordenar(new byte[]{2, 1}));
            } finally { cliente.abortar(); }
        }
    }

    @Test
    void prazoTambemAbrangeCabecalhoDeServidorQueNaoResponde() throws Exception {
        try (ServerSocket escuta = new ServerSocket(0)) {
            assertThrows(SocketTimeoutException.class,
                    () -> new Cliente("127.0.0.1", escuta.getLocalPort(), 100));
        }
    }

    @Test
    void validaVetoresAntesDeTransmitir() throws Exception {
        try (ServidorSimulado servidor = new ServidorSimulado(1);
             Cliente cliente = new Cliente("127.0.0.1", servidor.endereco().porta())) {
            assertThrows(NullPointerException.class, () -> cliente.ordenar(null));
            assertThrows(IllegalArgumentException.class,
                    () -> cliente.ordenar(new byte[Canal.LIMITE_ELEMENTOS + 1]));
            assertThrows(IllegalArgumentException.class,
                    () -> cliente.mergear(new byte[Canal.LIMITE_ELEMENTOS], new byte[1]));
            assertThrows(NullPointerException.class, () -> cliente.mergear(null, new byte[0]));
            assertEquals(1, cliente.capacidade());
        }
    }
}

package br.edu.grupo10.rede;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.*;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(30)
class ServidorTest {
    private Servidor iniciar() throws IOException {
        Servidor servidor = new Servidor(0);
        servidor.iniciar();
        return servidor;
    }

    private Socket conectar(Servidor servidor) throws IOException {
        Socket socket = new Socket("127.0.0.1", servidor.porta());
        socket.setSoTimeout(5_000);
        return socket;
    }

    @Test
    void ordenaPelaRedeComReconexoesEVariosPedidos() throws Exception {
        try (Servidor servidor = iniciar()) {
            for (int sessao = 0; sessao < 3; sessao++) {
                try (Cliente cliente = new Cliente("127.0.0.1", servidor.porta())) {
                    for (int tamanho : new int[]{0, 1, 7, 100_003}) {
                        byte[] entrada = new byte[tamanho];
                        new Random(10 + sessao).nextBytes(entrada);
                        byte[] esperado = entrada.clone();
                        Arrays.sort(esperado);
                        assertArrayEquals(esperado, cliente.ordenar(entrada));
                    }
                }
            }
        }
    }

    @Test
    void protocoloExigeBuscaPreservaResultadoEPermiteMerge() throws Exception {
        try (Servidor servidor = iniciar(); Socket socket = conectar(servidor);
             Canal canal = new Canal(socket)) {
            canal.enviar(new Comunicado.BuscarResultado());
            assertInstanceOf(Comunicado.Erro.class, canal.receber());
            canal.enviar(new Comunicado.Ordenar(new byte[]{127, -128, 0, -1, -1}));
            assertInstanceOf(Comunicado.OrdenacaoPronta.class, canal.receber());
            canal.enviar(new Comunicado.Ordenar(new byte[]{42}));
            assertInstanceOf(Comunicado.Erro.class, canal.receber());
            canal.enviar(new Comunicado.Mergear(new byte[0], new byte[0]));
            assertInstanceOf(Comunicado.Erro.class, canal.receber());
            canal.enviar(new Comunicado.BuscarResultado());
            assertArrayEquals(new byte[]{-128, -1, -1, 0, 127},
                    assertInstanceOf(Comunicado.Resultado.class, canal.receber()).vetor());
            canal.enviar(new Comunicado.BuscarResultado());
            assertInstanceOf(Comunicado.Erro.class, canal.receber());
            canal.enviar(new Comunicado.Mergear(new byte[]{2, 1}, new byte[0]));
            assertInstanceOf(Comunicado.Erro.class, canal.receber());
            canal.enviar(new Comunicado.Mergear(new byte[]{-128, 3}, new byte[]{-1, 3, 127}));
            assertInstanceOf(Comunicado.MergeamentoPronto.class, canal.receber());
            canal.enviar(new Comunicado.BuscarResultado());
            assertArrayEquals(new byte[]{-128, -1, 3, 3, 127},
                    assertInstanceOf(Comunicado.Resultado.class, canal.receber()).vetor());
            canal.enviar(new Comunicado.OrdenacaoPronta());
            assertInstanceOf(Comunicado.Erro.class, canal.receber());
            canal.enviar(new Comunicado.Encerrar());
        }
    }

    @Test
    void naoAtendeSegundoClienteAntesDoEncerramentoDoPrimeiro() throws Exception {
        try (Servidor servidor = iniciar(); Socket primeiro = conectar(servidor);
             Canal canal = new Canal(primeiro); Socket segundo = conectar(servidor)) {
            segundo.setSoTimeout(200);
            assertThrows(SocketTimeoutException.class, () -> segundo.getInputStream().read());
            canal.enviar(new Comunicado.Encerrar());
            segundo.setSoTimeout(5_000);
            try (Canal proximo = new Canal(segundo)) {
                proximo.enviar(new Comunicado.Ordenar(new byte[]{2, 1}));
                assertInstanceOf(Comunicado.OrdenacaoPronta.class, proximo.receber());
                proximo.enviar(new Comunicado.Encerrar());
            }
        }
    }

    @Test
    void quedaAbruptaNaoImpedeNovaSessao() throws Exception {
        try (Servidor servidor = iniciar()) {
            try (Socket socket = conectar(servidor); Canal ignorado = new Canal(socket)) {
                // Fecha sem enviar Encerrar.
            }
            try (Cliente cliente = new Cliente("127.0.0.1", servidor.porta())) {
                assertArrayEquals(new byte[]{1, 2}, cliente.ordenar(new byte[]{2, 1}));
            }
        }
    }

    @Test
    void rejeitaObjetoForaDoProtocoloEContinuaDisponivel() throws Exception {
        try (Servidor servidor = iniciar()) {
            for (Object objeto : new Object[]{new ArrayList<>(), "nao e comunicado", null,
                    new Comunicado.Ordenar(new byte[Canal.LIMITE_ELEMENTOS + 1])}) {
                try (Socket socket = conectar(servidor)) {
                    ObjectOutputStream saida = new ObjectOutputStream(socket.getOutputStream());
                    saida.flush();
                    ObjectInputStream entrada = new ObjectInputStream(socket.getInputStream());
                    try {
                        saida.writeObject(objeto);
                        saida.flush();
                    } catch (IOException erro) {
                        // O filtro pode fechar a conexao durante o envio do vetor excessivo.
                    }
                    assertThrows(IOException.class, entrada::readObject);
                }
            }
            try (Cliente cliente = new Cliente("127.0.0.1", servidor.porta())) {
                assertArrayEquals(new byte[]{0}, cliente.ordenar(new byte[]{0}));
            }
        }
    }

    @Test
    void desativacaoFechaConexaoSemCabecalhoELiberaPorta() throws Exception {
        Servidor servidor = iniciar();
        try (Socket socket = conectar(servidor)) {
            aguardarThread("SupervisoraDeConexao");
            servidor.close();
            // Pode haver um cabecalho de ObjectOutputStream ja enviado antes do close.
            assertTrue(socket.getInputStream().readAllBytes().length <= 4);
            assertSemThreadsDoServidor();
            assertThrows(IOException.class, () -> new Socket("127.0.0.1", servidor.porta()));
            assertThrows(IllegalStateException.class, servidor::iniciar);
        } finally {
            servidor.close();
        }
    }

    @Test
    void desativacaoCancelaOrdenacaoEAguardaWorkers() throws Exception {
        Servidor servidor = iniciar();
        try (Socket socket = conectar(servidor); Canal canal = new Canal(socket)) {
            byte[] vetor = new byte[5_000_000];
            new Random(10).nextBytes(vetor);
            canal.enviar(new Comunicado.Ordenar(vetor));
            aguardarThread("ordenadora-");
            servidor.close();
            assertSemThreadsDoServidor();
            assertTrue(Thread.getAllStackTraces().keySet().stream().noneMatch(t -> t.isAlive()
                    && (t.getName().startsWith("ordenadora-") || t.getName().startsWith("juntadora-"))));
        } finally {
            servidor.close();
        }
    }

    @Test
    void fechaAntesDeIniciarERejeitaSegundoInicio() throws Exception {
        Servidor fechado = new Servidor(0);
        fechado.close();
        assertThrows(IllegalStateException.class, fechado::iniciar);
        try (Servidor servidor = iniciar()) {
            assertThrows(IllegalStateException.class, servidor::iniciar);
        }
    }

    private static void aguardarThread(String prefixo) {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < limite) {
            if (Thread.getAllStackTraces().keySet().stream()
                    .anyMatch(t -> t.isAlive() && t.getName().startsWith(prefixo))) return;
            Thread.yield();
        }
        fail("Thread nao iniciou: " + prefixo);
    }

    private static void assertSemThreadsDoServidor() {
        assertTrue(Thread.getAllStackTraces().keySet().stream().noneMatch(t -> t.isAlive()
                && (t.getName().equals("AceitadoraDeConexao")
                || t.getName().equals("SupervisoraDeConexao"))));
    }
}

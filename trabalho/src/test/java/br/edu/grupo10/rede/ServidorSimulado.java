package br.edu.grupo10.rede;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

/** Servidor controlavel para verificar contratos e concorrencia sem medir tempos. */
final class ServidorSimulado implements AutoCloseable {
    interface Acao { void executar() throws Exception; }
    private final ServerSocket escuta = new ServerSocket(0);
    private final Thread thread;
    private final AtomicReference<Socket> conexao = new AtomicReference<>();
    private volatile boolean fechado;
    private volatile Throwable falha;
    final List<byte[]> ordenacoes = new CopyOnWriteArrayList<>();
    final List<Integer> merges = new CopyOnWriteArrayList<>();
    volatile Acao antesOrdenar = () -> { };
    volatile Acao antesMergear = () -> { };
    volatile UnaryOperator<Comunicado> alterarResposta = mensagem -> mensagem;

    ServidorSimulado(int capacidade) throws IOException {
        thread = new Thread(() -> executar(capacidade), "servidor-simulado");
        thread.start();
    }

    Endereco endereco() { return new Endereco("127.0.0.1", escuta.getLocalPort()); }

    void derrubarConexao() throws IOException { conexao.get().close(); }

    private void executar(int capacidade) {
        while (!fechado) {
            try (Socket socket = escuta.accept()) {
                conexao.set(socket);
                if (fechado) return;
                try (Canal canal = new Canal(socket)) {
                    byte[] resultado = null;
                    while (!fechado) {
                        Comunicado pedido = canal.receber();
                        Comunicado resposta;
                        if (pedido instanceof Comunicado.Encerrar) break;
                        if (pedido instanceof Comunicado.ConsultarCapacidade) {
                            resposta = new Comunicado.Capacidade(capacidade);
                        } else if (pedido instanceof Comunicado.Ordenar ordenar) {
                            resultado = ordenar.vetor();
                            ordenacoes.add(resultado.clone());
                            antesOrdenar.executar();
                            Arrays.sort(resultado);
                            resposta = new Comunicado.OrdenacaoPronta();
                        } else if (pedido instanceof Comunicado.Mergear mergear) {
                            merges.add(mergear.esquerda().length + mergear.direita().length);
                            antesMergear.executar();
                            resultado = Operacoes.mergear(mergear.esquerda(), mergear.direita());
                            resposta = new Comunicado.MergeamentoPronto();
                        } else if (pedido instanceof Comunicado.BuscarResultado) {
                            resposta = new Comunicado.Resultado(resultado);
                            resultado = null;
                        } else throw new AssertionError("Pedido inesperado: " + pedido);
                        canal.enviar(alterarResposta.apply(resposta));
                    }
                }
            } catch (IOException ignorado) {
                // Queda de conexao e abortamento fazem parte dos cenarios testados.
            } catch (Throwable erro) {
                if (!fechado) falha = erro;
            } finally {
                conexao.set(null);
            }
        }
    }

    @Override
    public void close() throws Exception {
        fechado = true;
        escuta.close();
        Socket socket = conexao.get();
        if (socket != null) socket.close();
        thread.interrupt();
        thread.join(5_000);
        if (thread.isAlive()) throw new AssertionError("Servidor simulado nao terminou.");
        if (falha != null) throw new AssertionError("Falha no servidor simulado.", falha);
    }
}

package br.edu.grupo10.rede;

import br.edu.grupo10.ordenacao.ParallelMergeSort;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

/** Atende uma unica sessao por vez; a aceitadora aguarda a supervisora com join. */
public final class Servidor implements AutoCloseable {
    private final ServerSocket escuta;
    private final ParallelMergeSort ordenador;
    private final AceitadoraDeConexao aceitadora;
    private final Object trava = new Object();
    private volatile boolean encerrado;
    private Socket conexao;
    private SupervisoraDeConexao supervisora;
    private boolean iniciado;

    public Servidor(int porta) throws IOException {
        // Preserva a regra de processadores disponiveis - 1 da atividade 1.
        ordenador = new ParallelMergeSort(ParallelMergeSort.calcularQuantidadeThreads(), false);
        escuta = new ServerSocket(porta);
        aceitadora = new AceitadoraDeConexao();
    }

    public int porta() { return escuta.getLocalPort(); }

    public void iniciar() {
        synchronized (trava) {
            if (iniciado || encerrado) throw new IllegalStateException("Servidor indisponivel.");
            iniciado = true;
            aceitadora.start();
        }
    }

    private void aceitar() {
        while (!encerrado) {
            try {
                Socket socket = escuta.accept();
                synchronized (trava) {
                    if (encerrado) {
                        socket.close();
                        return;
                    }
                    conexao = socket;
                    supervisora = new SupervisoraDeConexao(socket);
                    supervisora.start();
                }
                // Nenhum outro cliente e atendido enquanto esta sessao estiver aberta.
                supervisora.join();
                synchronized (trava) {
                    conexao = null;
                    supervisora = null;
                }
            } catch (IOException erro) {
                if (!encerrado) System.err.println("Falha ao aceitar conexao: " + erro.getMessage());
            } catch (InterruptedException erro) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void atender(Socket socket) {
        try (socket; Canal canal = new Canal(socket)) {
            byte[] resultado = null;
            while (!encerrado) {
                Comunicado mensagem = canal.receber();
                if (mensagem instanceof Comunicado.Encerrar) return;
                try {
                    if (mensagem instanceof Comunicado.ConsultarCapacidade) {
                        canal.enviar(new Comunicado.Capacidade(ordenador.getQuantidadeThreadsOrdenadoras()));
                    } else if (mensagem instanceof Comunicado.BuscarResultado) {
                        if (resultado == null) {
                            canal.enviar(new Comunicado.Erro("Nenhum resultado disponivel."));
                        } else {
                            canal.enviar(new Comunicado.Resultado(resultado));
                            resultado = null;
                        }
                    } else if (mensagem instanceof Comunicado.Ordenar pedido) {
                        if (resultado != null) {
                            canal.enviar(new Comunicado.Erro("Busque o resultado anterior primeiro."));
                            continue;
                        }
                        byte[] vetor = pedido.vetor();
                        if (vetor.length > Canal.LIMITE_ELEMENTOS) {
                            throw new IllegalArgumentException("Vetor excede o limite de elementos.");
                        }
                        ordenador.ordenar(vetor);
                        resultado = vetor;
                        canal.enviar(new Comunicado.OrdenacaoPronta());
                    } else if (mensagem instanceof Comunicado.Mergear pedido) {
                        if (resultado != null) {
                            canal.enviar(new Comunicado.Erro("Busque o resultado anterior primeiro."));
                            continue;
                        }
                        resultado = Operacoes.mergear(pedido.esquerda(), pedido.direita());
                        canal.enviar(new Comunicado.MergeamentoPronto());
                    } else {
                        canal.enviar(new Comunicado.Erro("Mensagem inesperada do cliente."));
                    }
                } catch (IllegalArgumentException | NullPointerException erro) {
                    canal.enviar(new Comunicado.Erro("Pedido invalido: " + erro.getMessage()));
                }
            }
        } catch (IOException erro) {
            if (!encerrado) System.err.println("Sessao encerrada: " + erro.getMessage());
        } catch (InterruptedException erro) {
            Thread.currentThread().interrupt();
        }
    }

    private final class AceitadoraDeConexao extends Thread {
        private AceitadoraDeConexao() { super("AceitadoraDeConexao"); }

        @Override
        public void run() { aceitar(); }
    }

    private final class SupervisoraDeConexao extends Thread {
        private final Socket socket;

        private SupervisoraDeConexao(Socket socket) {
            super("SupervisoraDeConexao");
            this.socket = socket;
        }

        @Override
        public void run() { atender(socket); }
    }

    @Override
    public void close() throws IOException {
        IOException falha = null;
        synchronized (trava) {
            encerrado = true;
            try { escuta.close(); } catch (IOException erro) { falha = erro; }
            if (supervisora != null) supervisora.interrupt();
            if (conexao != null) {
                try { conexao.close(); } catch (IOException erro) { falha = erro; }
            }
        }
        // Aguarda inclusive a ordenacao cancelada e suas threads internas.
        boolean interrompida = false;
        while (aceitadora.isAlive()) {
            try { aceitadora.join(); }
            catch (InterruptedException erro) { interrompida = true; }
        }
        if (interrompida) Thread.currentThread().interrupt();
        if (falha != null) throw falha;
    }
}

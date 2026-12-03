package br.edu.grupo10.rede;

import br.edu.grupo10.ordenacao.ParallelMergeSort;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Atende uma unica sessao por vez; a aceitadora aguarda a supervisora com join. */
public final class Servidor implements AutoCloseable {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private final ServerSocket escuta;
    private final int portaEscuta;
    private final ParallelMergeSort ordenador;
    private final AceitadoraDeConexao aceitadora;
    private final boolean logsHabilitados;
    private final Object trava = new Object();
    private volatile boolean encerrado;
    private Socket conexao;
    private SupervisoraDeConexao supervisora;
    private boolean iniciado;

    public Servidor(int porta) throws IOException {
        this(porta, false);
    }

    public Servidor(int porta, boolean logsHabilitados) throws IOException {
        // Preserva a regra de processadores disponiveis - 1 da atividade 1.
        ordenador = new ParallelMergeSort(ParallelMergeSort.calcularQuantidadeThreads(), false);
        escuta = new ServerSocket(porta);
        portaEscuta = escuta.getLocalPort();
        aceitadora = new AceitadoraDeConexao();
        this.logsHabilitados = logsHabilitados;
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
        SocketAddress cliente = socket.getRemoteSocketAddress();
        logar(cliente, "Cliente conectado (sessao iniciada).");
        try (socket; Canal canal = new Canal(socket)) {
            byte[] resultado = null;
            while (!encerrado) {
                Comunicado mensagem = canal.receber();
                if (mensagem instanceof Comunicado.Encerrar) {
                    logar(cliente, "Acao: Encerrar recebido -> cliente finalizou a sessao.");
                    return;
                }
                try {
                    if (mensagem instanceof Comunicado.ConsultarCapacidade) {
                        int cap = ordenador.getQuantidadeThreadsOrdenadoras();
                        canal.enviar(new Comunicado.Capacidade(cap));
                        logar(cliente, String.format(
                                "Acao: ConsultarCapacidade -> respondeu capacidade = %d threads.", cap));
                    } else if (mensagem instanceof Comunicado.BuscarResultado) {
                        if (resultado == null) {
                            canal.enviar(new Comunicado.Erro("Nenhum resultado disponivel."));
                            logar(cliente, "Acao: BuscarResultado rejeitado (nenhum resultado pendente).");
                        } else {
                            int tamanho = resultado.length;
                            canal.enviar(new Comunicado.Resultado(resultado));
                            resultado = null;
                            logar(cliente, String.format(
                                    "Acao: BuscarResultado -> enviou vetor com %,d elementos.", tamanho));
                        }
                    } else if (mensagem instanceof Comunicado.Ordenar pedido) {
                        if (resultado != null) {
                            canal.enviar(new Comunicado.Erro("Busque o resultado anterior primeiro."));
                            logar(cliente, "Acao: Ordenar rejeitado (resultado anterior ainda pendente).");
                            continue;
                        }
                        byte[] vetor = pedido.vetor();
                        if (vetor.length > Canal.LIMITE_ELEMENTOS) {
                            throw new IllegalArgumentException("Vetor excede o limite de elementos.");
                        }
                        logar(cliente, String.format(
                                "Acao: Ordenar recebido (%,d elementos) -> ordenando com %d threads...",
                                vetor.length, ordenador.getQuantidadeThreadsOrdenadoras()));
                        long inicio = System.nanoTime();
                        ordenador.ordenar(vetor);
                        double duracaoMs = (System.nanoTime() - inicio) / 1_000_000.0;
                        resultado = vetor;
                        canal.enviar(new Comunicado.OrdenacaoPronta());
                        logar(cliente, String.format(
                                "Acao: Ordenar concluido (%,d elementos em %.3f ms) -> enviou OrdenacaoPronta.",
                                vetor.length, duracaoMs));
                    } else if (mensagem instanceof Comunicado.Mergear pedido) {
                        if (resultado != null) {
                            canal.enviar(new Comunicado.Erro("Busque o resultado anterior primeiro."));
                            logar(cliente, "Acao: Mergear rejeitado (resultado anterior ainda pendente).");
                            continue;
                        }
                        byte[] esquerda = pedido.esquerda();
                        byte[] direita = pedido.direita();
                        logar(cliente, String.format(
                                "Acao: Mergear recebido (esquerda=%,d + direita=%,d elementos)...",
                                esquerda.length, direita.length));
                        long inicio = System.nanoTime();
                        resultado = Operacoes.mergear(esquerda, direita);
                        double duracaoMs = (System.nanoTime() - inicio) / 1_000_000.0;
                        canal.enviar(new Comunicado.MergeamentoPronto());
                        logar(cliente, String.format(
                                "Acao: Mergear concluido (total=%,d elementos em %.3f ms) -> enviou MergeamentoPronto.",
                                resultado.length, duracaoMs));
                    } else {
                        canal.enviar(new Comunicado.Erro("Mensagem inesperada do cliente."));
                        logar(cliente, "Acao invalida: mensagem inesperada (" + mensagem.getClass().getSimpleName() + ").");
                    }
                } catch (IllegalArgumentException | NullPointerException erro) {
                    canal.enviar(new Comunicado.Erro("Pedido invalido: " + erro.getMessage()));
                    logar(cliente, "Acao invalida -> respondeu Erro: " + erro.getMessage());
                }
            }
        } catch (IOException erro) {
            if (!encerrado) System.err.println("Sessao encerrada: " + erro.getMessage());
        } catch (InterruptedException erro) {
            Thread.currentThread().interrupt();
            logar(cliente, "Operacao interrompida.");
        } finally {
            logar(cliente, "Sessao encerrada. Aguardando proximo cliente.");
        }
    }

    private void logar(SocketAddress cliente, String mensagem) {
        if (!logsHabilitados) return;
        System.out.printf("[%s] [Porta %d | Cliente %s] %s%n",
                LocalTime.now().format(HORA), portaEscuta, cliente, mensagem);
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

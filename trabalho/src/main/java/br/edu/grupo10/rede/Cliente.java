package br.edu.grupo10.rede;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Objects;

/** Uma sessao com um servidor. Acesso por uma unica thread coordenadora. */
public final class Cliente implements AutoCloseable {
    private final Socket socket;
    private final Canal canal;
    private Class<? extends Comunicado> confirmacaoPendente;
    private int tamanhoPendente;

    public Cliente(String host, int porta) throws IOException {
        this(host, porta, 120_000);
    }

    Cliente(String host, int porta, int prazoLeitura) throws IOException {
        socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, porta), 5_000);
            socket.setSoTimeout(prazoLeitura);
            canal = new Canal(socket);
        } catch (IOException | RuntimeException erro) {
            socket.close();
            throw erro;
        }
    }

    public byte[] ordenar(byte[] vetor) throws IOException {
        solicitarOrdenacao(vetor);
        return receberResultado();
    }

    public int capacidade() throws IOException {
        verificarLivre();
        canal.enviar(new Comunicado.ConsultarCapacidade());
        Comunicado resposta = canal.receber();
        if (resposta instanceof Comunicado.Capacidade capacidade && capacidade.threadsOrdenadoras() > 0) {
            return capacidade.threadsOrdenadoras();
        }
        throw inesperada(resposta);
    }

    public byte[] mergear(byte[] esquerda, byte[] direita) throws IOException {
        solicitarMergeamento(esquerda, direita);
        return receberResultado();
    }

    void solicitarOrdenacao(byte[] vetor) throws IOException {
        verificarLivre();
        Objects.requireNonNull(vetor, "Vetor ausente.");
        if (vetor.length > Canal.LIMITE_ELEMENTOS) {
            throw new IllegalArgumentException("Vetor excede o limite de elementos.");
        }
        canal.enviar(new Comunicado.Ordenar(vetor));
        confirmacaoPendente = Comunicado.OrdenacaoPronta.class;
        tamanhoPendente = vetor.length;
    }

    void solicitarMergeamento(byte[] esquerda, byte[] direita) throws IOException {
        verificarLivre();
        Objects.requireNonNull(esquerda, "Parte esquerda ausente.");
        Objects.requireNonNull(direita, "Parte direita ausente.");
        long tamanho = (long) esquerda.length + direita.length;
        if (tamanho > Canal.LIMITE_ELEMENTOS) {
            throw new IllegalArgumentException("Resultado excede o limite de elementos.");
        }
        canal.enviar(new Comunicado.Mergear(esquerda, direita));
        confirmacaoPendente = Comunicado.MergeamentoPronto.class;
        tamanhoPendente = (int) tamanho;
    }

    byte[] receberResultado() throws IOException {
        if (confirmacaoPendente == null) throw new IllegalStateException("Nenhum pedido pendente.");
        Comunicado resposta = canal.receber();
        if (!confirmacaoPendente.isInstance(resposta)) {
            confirmacaoPendente = null;
            throw inesperada(resposta);
        }
        canal.enviar(new Comunicado.BuscarResultado());
        resposta = canal.receber();
        confirmacaoPendente = null;
        if (resposta instanceof Comunicado.Resultado resultado) {
            byte[] vetor = resultado.vetor();
            if (vetor.length != tamanhoPendente) throw new IOException("Tamanho do resultado incorreto.");
            return vetor;
        }
        throw inesperada(resposta);
    }

    private void verificarLivre() {
        if (confirmacaoPendente != null) throw new IllegalStateException("Ha um pedido pendente.");
    }

    void abortar() throws IOException { socket.close(); }

    private static IOException inesperada(Comunicado resposta) {
        return new IOException(resposta instanceof Comunicado.Erro erro
                ? erro.mensagem() : "Resposta inesperada do servidor.");
    }

    @Override
    public void close() throws IOException {
        try { canal.enviar(new Comunicado.Encerrar()); }
        finally { socket.close(); }
    }
}
